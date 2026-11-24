package com.mpteam4.seoulrecyclingguide;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.mpteam4.seoulrecyclingguide.data.RegionRepository;
import com.mpteam4.seoulrecyclingguide.model.RegionArea;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class RegionSelection {

    private static final String PREFS = "seoul_recycling";
    private static final String KEY_ADDRESS = "address";
    private static final String KEY_AREA_ID = "selected_area_id";

    private RegionSelection() {
    }

    public static RegionArea selected(Context context) {
        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREFS,
                        Context.MODE_PRIVATE
                );

        String id = preferences.getString(KEY_AREA_ID, "");

        if (id == null || id.isEmpty()) {
            return null;
        }

        try (RegionRepository repository =
                     new RegionRepository(context)) {
            return repository.area(id);

        } catch (RuntimeException error) {
            Log.e(
                    "RegionSelection",
                    "Could not read selected region",
                    error
            );
            return null;
        }
    }

    public static void save(Context context, RegionArea area) {
        context.getSharedPreferences(
                        PREFS,
                        Context.MODE_PRIVATE
                )
                .edit()
                .putString(
                        KEY_ADDRESS,
                        "서울특별시 " + area.district
                )
                .putString(KEY_AREA_ID, area.id)
                .apply();
    }

    public static void choose(
            Activity activity,
            Consumer<RegionArea> onSelected
    ) {
        choose(activity, onSelected, true);
    }

    /** 위치 찾기 화면에서 다시 수동 선택을 열 때는 위치 화면을 중첩하지 않는다. */
    public static void chooseManual(
            Activity activity,
            Consumer<RegionArea> onSelected
    ) {
        choose(activity, onSelected, false);
    }

    private static void choose(
            Activity activity,
            Consumer<RegionArea> onSelected,
            boolean allowLocation
    ) {
        List<String> districts;

        try (RegionRepository repository =
                     new RegionRepository(activity)) {
            districts = repository.districts();

        } catch (RuntimeException error) {
            showError(activity);
            return;
        }

        if (districts.isEmpty()) {
            showError(activity);
            return;
        }

        RegionArea current = selected(activity);

        int checked = -1;

        if (current != null) {
            checked = districts.indexOf(current.district);
        }

        ChoiceAdapter adapter = new ChoiceAdapter(
                activity,
                districts,
                checked
        );

        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle("① 구 선택")
                .setSingleChoiceItems(adapter, checked, null)
                .setPositiveButton("다음", null)
                .setNegativeButton("취소", null);
        if (allowLocation) {
            builder.setNeutralButton(R.string.region_location_action,
                    (ignored, which) -> activity.startActivity(
                            new Intent(activity, RegionLocationActivity.class)));
        }
        AlertDialog dialog = builder.create();

        dialog.setOnShowListener(ignored -> {
            ListView list = dialog.getListView();

            list.setOnItemClickListener(
                    (parent, view, position, id) -> {
                        adapter.select(position);

                        dialog.getButton(
                                AlertDialog.BUTTON_POSITIVE
                        ).setEnabled(true);
                    }
            );

            dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE
            ).setEnabled(adapter.selectedIndex >= 0);

            dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE
            ).setOnClickListener(view -> {
                if (adapter.selectedIndex < 0) {
                    return;
                }

                String district =
                        districts.get(adapter.selectedIndex);

                if (showAreaPicker(
                        activity,
                        district,
                        current,
                        onSelected,
                        allowLocation
                )) {
                    dialog.dismiss();
                }
            });
        });

        dialog.show();
    }

    private static boolean showAreaPicker(
            Activity activity,
            String district,
            RegionArea current,
            Consumer<RegionArea> onSelected,
            boolean allowLocation
    ) {
        List<RegionArea> areas;

        try (RegionRepository repository =
                     new RegionRepository(activity)) {
            areas = repository.areas(district);

        } catch (RuntimeException error) {
            showError(activity);
            return false;
        }

        if (areas.isEmpty()) {
            Toast.makeText(
                    activity,
                    district + "의 배출구역 데이터가 없습니다.",
                    Toast.LENGTH_LONG
            ).show();

            return false;
        }
        // No additional choice is needed when only one record exists.
        if (areas.size() == 1) {
            onSelected.accept(areas.get(0));
            return true;
        }

        List<String> labels = new ArrayList<>();
        int checked = -1;

        for (int index = 0; index < areas.size(); index++) {
            RegionArea area = areas.get(index);
            labels.add(pickerLabel(area));

            if (current != null
                    && current.id.equals(area.id)) {
                checked = index;
            }
        }

        ChoiceAdapter adapter = new ChoiceAdapter(
                activity,
                labels,
                checked
        );

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("② " + district + " · 동·배출구역 선택")
                .setSingleChoiceItems(adapter, checked, null)
                .setPositiveButton("선택 완료", null)
                .setNeutralButton("구 다시 선택", null)
                .setNegativeButton("취소", null)
                .create();

        dialog.setOnShowListener(ignored -> {
            ListView list = dialog.getListView();

            list.setOnItemClickListener(
                    (parent, view, position, id) -> {
                        adapter.select(position);

                        dialog.getButton(
                                AlertDialog.BUTTON_POSITIVE
                        ).setEnabled(true);
                    }
            );

            dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE
            ).setEnabled(adapter.selectedIndex >= 0);

            dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE
            ).setOnClickListener(view -> {
                if (adapter.selectedIndex < 0) {
                    return;
                }

                RegionArea chosen =
                        areas.get(adapter.selectedIndex);

                // The caller saves the confirmed selection,
                // just as in the original implementation.
                onSelected.accept(chosen);
                dialog.dismiss();
            });

            dialog.getButton(
                    AlertDialog.BUTTON_NEUTRAL
            ).setOnClickListener(view -> {
                dialog.dismiss();
                choose(activity, onSelected, allowLocation);
            });
        });

        dialog.show();
        return true;
    }

    /**
     * Do not interpret a missing target area as "the whole district".
     */
    private static String pickerLabel(RegionArea area) {
        return displayLabel(area);
    }

    public static String displayLabel(RegionArea area) {
        String name = clean(area.areaName);
        String target = clean(area.targetArea);
        String district = clean(area.district);

        if (!district.isEmpty()) {
            if (name.equals(district + " 전체")) {
                name = "전체";
            }

            if (target.equals(district + " 전체")) {
                target = "전체";
            }
        }

        if (name.isEmpty() && target.isEmpty()) {
            return "전체";
        }

        if (name.isEmpty()) {
            return target;
        }

        if (target.isEmpty() || name.equals(target)) {
            return name;
        }

        return name + " · " + target;
    }



    private static String clean(String value) {
        if (value == null) {
            return "";
        }

        String text = value.trim();

        if (text.isEmpty()
                || "없음".equals(text)
                || "null".equalsIgnoreCase(text)) {
            return "";
        }

        return text;
    }

    private static void showError(Activity activity) {
        new AlertDialog.Builder(activity)
                .setTitle("지역 정보")
                .setMessage(R.string.region_data_error)
                .setPositiveButton(R.string.dialog_confirm, null)
                .show();
    }

    private static int dp(Context context, int value) {
        return Math.round(
                value * context.getResources()
                        .getDisplayMetrics().density
        );
    }

    private static final class ChoiceAdapter
            extends ArrayAdapter<String> {

        private int selectedIndex;

        ChoiceAdapter(
                Context context,
                List<String> labels,
                int selectedIndex
        ) {
            super(
                    context,
                    android.R.layout.simple_list_item_1,
                    labels
            );

            this.selectedIndex = selectedIndex;
        }

        void select(int position) {
            selectedIndex = position;
            notifyDataSetChanged();
        }

        @Override
        public View getView(
                int position,
                View convertView,
                ViewGroup parent
        ) {
            TextView row;

            if (convertView instanceof TextView) {
                row = (TextView) convertView;
            } else {
                row = new TextView(getContext());

                row.setLayoutParams(
                        new android.widget.AbsListView.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                );
            }

            boolean isSelected = position == selectedIndex;

            row.setText(
                    (isSelected ? "✓  " : "") + getItem(position)
            );

            row.setTextSize(16);
            row.setSingleLine(false);
            row.setMaxLines(Integer.MAX_VALUE);
            row.setEllipsize(null);
            row.setMinHeight(dp(getContext(), 60));

            row.setPadding(
                    dp(getContext(), 18),
                    dp(getContext(), 14),
                    dp(getContext(), 18),
                    dp(getContext(), 14)
            );

            row.setLineSpacing(dp(getContext(), 3), 1f);

            row.setTextColor(
                    isSelected ? 0xFFFFFFFF : 0xFF183F2C
            );

            row.setTypeface(
                    null,
                    isSelected ? Typeface.BOLD : Typeface.NORMAL
            );

            GradientDrawable background =
                    new GradientDrawable();

            background.setColor(
                    isSelected ? 0xFF185C3A : 0xFFF3FAF5
            );

            background.setCornerRadius(
                    dp(getContext(), 12)
            );

            row.setBackground(background);
            row.setActivated(isSelected);

            return row;
        }
    }
}

