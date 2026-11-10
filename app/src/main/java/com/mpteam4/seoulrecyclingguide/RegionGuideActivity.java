package com.mpteam4.seoulrecyclingguide;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.mpteam4.seoulrecyclingguide.data.RegionRepository;
import com.mpteam4.seoulrecyclingguide.model.RegionArea;
import com.mpteam4.seoulrecyclingguide.model.RegionSchedule;

import java.util.List;

public class RegionGuideActivity extends Activity {
    public static final String EXTRA_WASTE_TYPE = "waste_type";

    public static Intent createIntent(Context context, String wasteType) {
        Intent intent = new Intent(context, RegionGuideActivity.class);
        if (wasteType != null) {
            intent.putExtra(EXTRA_WASTE_TYPE, wasteType);
        }
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_region_guide);
        View root = findViewById(R.id.regionGuideRoot);
        applySystemBarInsets(root);
        findViewById(R.id.buttonRegionBack).setOnClickListener(view -> finish());
        findViewById(R.id.buttonRegionChange).setOnClickListener(view ->
                RegionSelection.choose(this, area -> {
                    RegionSelection.save(this, area);
                    render();
                }));
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        TextView areaText = findViewById(R.id.textRegionArea);
        TextView metadata = findViewById(R.id.textRegionMetadata);
        TextView note = findViewById(R.id.textRegionNote);
        LinearLayout list = findViewById(R.id.regionScheduleList);
        list.removeAllViews();

        RegionArea area = RegionSelection.selected(this);
        if (area == null) {
            areaText.setText(R.string.region_no_area);
            metadata.setVisibility(View.GONE);
            note.setVisibility(View.GONE);
            return;
        }

        areaText.setText("서울특별시 " + area.district + "\n" + area.selectionLabel());
        String place = area.placeType + " · " + area.place;
        metadata.setText(getString(R.string.region_metadata, place,
                area.department, area.phone, area.dataDate));
        metadata.setVisibility(View.VISIBLE);
        note.setText(getString(R.string.region_no_collection, area.noCollection));
        note.setVisibility(View.VISIBLE);

        String filter = getIntent().getStringExtra(EXTRA_WASTE_TYPE);
        try (RegionRepository repository = new RegionRepository(this)) {
            List<RegionSchedule> schedules = repository.schedules(area.id);
            for (RegionSchedule schedule : schedules) {
                if (filter != null && !filter.equals(schedule.wasteType)) {
                    continue;
                }
                View card = getLayoutInflater().inflate(R.layout.item_region_schedule, list, false);
                ((TextView) card.findViewById(R.id.textScheduleType))
                        .setText(typeName(schedule.wasteType));
                ((TextView) card.findViewById(R.id.textScheduleDays))
                        .setText(schedule.weekdays.isEmpty()
                                ? getString(R.string.region_weekdays_unknown)
                                : getString(R.string.region_weekdays, schedule.weekdays));
                TextView time = card.findViewById(R.id.textScheduleTime);
                if (schedule.start.isEmpty() || schedule.end.isEmpty()) {
                    time.setVisibility(View.GONE);
                } else {
                    time.setText(getString(R.string.region_time,
                            displayTime(schedule.start), displayTime(schedule.end)));
                }
                ((TextView) card.findViewById(R.id.textScheduleMethod)).setText(
                        schedule.method.isEmpty()
                                ? getString(R.string.region_method_unknown) : schedule.method);
                ((TextView) card.findViewById(R.id.textSchedulePlace)).setText(
                        getString(R.string.region_place,
                                "bulk".equals(schedule.wasteType) ? area.bulkPlace : area.place));
                list.addView(card);
            }
        }
    }

    private int typeName(String type) {
        switch (type) {
            case "general": return R.string.home_general;
            case "food": return R.string.home_food;
            case "recycling": return R.string.home_recycling;
            default: return R.string.region_bulk;
        }
    }

    private String displayTime(String raw) {
        return "2400".equals(raw) ? "24:00" : raw;
    }

    private void applySystemBarInsets(View root) {
        final int left = root.getPaddingLeft();
        final int top = root.getPaddingTop();
        final int right = root.getPaddingRight();
        final int bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(left + bars.left, top + bars.top,
                    right + bars.right, bottom + bars.bottom);
            return insets;
        });
        root.post(() -> ViewCompat.requestApplyInsets(root));
    }
}
