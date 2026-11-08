package com.mpteam4.seoulrecyclingguide;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.mpteam4.seoulrecyclingguide.data.RegionRepository;
import com.mpteam4.seoulrecyclingguide.model.RegionArea;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Keeps the exact management-area ID while preserving the existing address preference. */
public final class RegionSelection {
    private static final String PREFS = "seoul_recycling";
    private static final String KEY_ADDRESS = "address";
    private static final String KEY_AREA_ID = "selected_area_id";

    private RegionSelection() {
    }

    public static RegionArea selected(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String id = preferences.getString(KEY_AREA_ID, "");
        if (id == null || id.isEmpty()) {
            return null;
        }
        try (RegionRepository repository = new RegionRepository(context)) {
            return repository.area(id);
        } catch (RuntimeException error) {
            Log.e("RegionSelection", "Could not read selected region", error);
            return null;
        }
    }

    public static void save(Context context, RegionArea area) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_ADDRESS, "서울특별시 " + area.district)
                .putString(KEY_AREA_ID, area.id)
                .apply();
    }

    public static void choose(Activity activity, Consumer<RegionArea> onSelected) {
        List<String> districts;
        Map<String, List<RegionArea>> areasByDistrict = new HashMap<>();
        try (RegionRepository repository = new RegionRepository(activity)) {
            districts = repository.districts();
            for (String district : districts) {
                areasByDistrict.put(district, repository.areas(district));
            }
        } catch (RuntimeException error) {
            new AlertDialog.Builder(activity)
                    .setMessage(R.string.region_data_error)
                    .setPositiveButton(R.string.dialog_confirm, null)
                    .show();
            return;
        }

        new AlertDialog.Builder(activity)
                .setTitle(R.string.region_choose_district)
                .setItems(districts.toArray(new String[0]), (dialog, selectedDistrict) -> {
                    List<RegionArea> areas = areasByDistrict.get(districts.get(selectedDistrict));
                    if (areas == null || areas.isEmpty()) {
                        return;
                    }
                    if (areas.size() == 1) {
                        onSelected.accept(areas.get(0));
                        return;
                    }
                    String[] labels = new String[areas.size()];
                    for (int index = 0; index < areas.size(); index++) {
                        labels[index] = areas.get(index).selectionLabel();
                    }
                    new AlertDialog.Builder(activity)
                            .setTitle(R.string.region_choose_area)
                            .setItems(labels, (areaDialog, selectedArea) ->
                                    onSelected.accept(areas.get(selectedArea)))
                            .setNegativeButton(R.string.region_cancel, null)
                            .show();
                })
                .setNegativeButton(R.string.region_cancel, null)
                .show();
    }
}
