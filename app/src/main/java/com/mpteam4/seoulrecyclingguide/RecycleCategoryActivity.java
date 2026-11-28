package com.mpteam4.seoulrecyclingguide;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ExpandableListAdapter;
import android.widget.ExpandableListView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.mpteam4.seoulrecyclingguide.adapter.RecycleGuideExpandableAdapter;
import com.mpteam4.seoulrecyclingguide.data.RecycleGuideRepository;
import com.mpteam4.seoulrecyclingguide.data.RegionRepository;
import com.mpteam4.seoulrecyclingguide.model.RecycleGroup;
import com.mpteam4.seoulrecyclingguide.model.RecycleGuide;
import com.mpteam4.seoulrecyclingguide.model.RegionArea;
import com.mpteam4.seoulrecyclingguide.model.RegionSchedule;

import org.json.JSONException;

import java.io.IOException;
import java.util.List;

/**
 * assets/data/recycle_guide.json 의 재활용 안내를 품목별 펼침 목록으로 보여주는 화면.
 */
public class RecycleCategoryActivity extends AppCompatActivity {

    private static final String TAG = "RecycleCategoryActivity";
    private RecycleGuideExpandableAdapter guideAdapter;

    public static Intent createIntent(Context context) {
        return new Intent(context, RecycleCategoryActivity.class);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 시스템이 다크 모드여도 이 앱의 배경은 항상 밝은 색이므로
        // 상태바/내비바 아이콘은 항상 검정으로 둔다 (다른 액티비티와 동일).
        EdgeToEdge.enable(
                this,
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.light(Color.TRANSPARENT, Color.argb(0x40, 0, 0, 0))
        );
        setContentView(R.layout.activity_recycle_category);

        View root = findViewById(R.id.recycleRoot);
        View buttonBack = findViewById(R.id.buttonBack);
        ExpandableListView categoryList = findViewById(R.id.listRecycleCategories);
        TextView subtitle = findViewById(R.id.textRecycleSubtitle);
        TextView message = findViewById(R.id.textRecycleError);

        applySystemBarInsets(root);
        buttonBack.setOnClickListener(view -> finish());
        findViewById(R.id.buttonCategoryRegionChange).setOnClickListener(view ->
                RegionSelection.choose(this, area -> {
                    RegionSelection.save(this, area);
                    renderRegion();
                }));
        findViewById(R.id.buttonCategoryRegionGuide).setOnClickListener(view ->
                startActivity(RegionGuideActivity.createIntent(this, null)));

        showGuide(categoryList, subtitle, message);

    }

    @Override
    protected void onResume() {
        super.onResume();
        renderRegion();
    }

    private void renderRegion() {
        TextView areaText = findViewById(R.id.textCategoryRegionArea);
        TextView dateText = findViewById(R.id.textCategoryRegionDate);
        View fullGuide = findViewById(R.id.buttonCategoryRegionGuide);
        RegionArea area = RegionSelection.selected(this);

        if (area == null) {
            areaText.setText(R.string.category_region_select);
            dateText.setVisibility(View.GONE);
            fullGuide.setVisibility(View.GONE);
            if (guideAdapter != null) {
                guideAdapter.setRegionData(null, null);
            }
            return;
        }

        areaText.setText(getString(R.string.category_region_area,
                area.district, RegionSelection.displayLabel(area)));
        dateText.setText(getString(R.string.category_region_date, area.dataDate));
        dateText.setVisibility(View.VISIBLE);
        fullGuide.setVisibility(View.VISIBLE);

        try (RegionRepository repository = new RegionRepository(this)) {
            List<RegionSchedule> schedules = repository.schedules(area.id);
            if (guideAdapter != null) {
                guideAdapter.setRegionData(area, schedules);
            }
        } catch (RuntimeException error) {
            Log.e(TAG, "지역 배출 일정을 읽지 못했습니다.", error);
            dateText.setText(R.string.region_data_error);
            if (guideAdapter != null) {
                guideAdapter.setRegionData(area, null);
            }
        }
    }

    /** 에셋 파일의 JSON을 읽어서 목록에 연결. */
    private void showGuide(ExpandableListView categoryList, TextView subtitle, TextView message) {
        try {
            RecycleGuide guide = RecycleGuideRepository.loadGuide(this);
            List<RecycleGroup> groups = RecycleGuideRepository.toGroups(guide);
            int detailCount = RecycleGuideRepository.countDetails(groups);

            guideAdapter = new RecycleGuideExpandableAdapter(this, groups);
            categoryList.setAdapter(guideAdapter);
            subtitle.setText(
                    "품목 " + groups.size()
                            + "개 · 안내 " + detailCount + "개 · 자료 " + guide.getVersion() + " 기준");

            categoryList.setOnGroupClickListener((parent, view, groupPosition, id) -> {
                // 펼쳐짐 / 접힘은 아래 메서드에서 처리하므로 기본 동작은 소비한다.
                toggleOnlyGroup(parent, groupPosition);
                return true;
            });

            if (!groups.isEmpty()) {
                categoryList.expandGroup(0);
            }
        } catch (IOException | JSONException exception) {
            Log.e(TAG, "재활용 안내 데이터를 읽지 못했습니다.", exception);
            subtitle.setText("assets/data/recycle_category.json");
            message.setVisibility(View.VISIBLE);
            message.setText("안내 데이터를 불러오지 못했어요.\n자산 파일(data/recycle_guide.json)을 확인해 주세요.");
        }
    }

    /** 한 번에 하나의 그룹만 펼쳐지도록 먼저 다른 그룹을 접고 눌린 그룹을 펼친다. */
    private void toggleOnlyGroup(ExpandableListView categoryList, int groupPosition) {
        boolean wasExpanded = categoryList.isGroupExpanded(groupPosition);
        ExpandableListAdapter adapter = categoryList.getExpandableListAdapter();

        for (int position = 0; position < adapter.getGroupCount(); position++) {
            if (categoryList.isGroupExpanded(position)) {
                categoryList.collapseGroup(position);
            }
        }

        // 이미 펼쳐져 있던 품목을 눌렀다면 접힌 상태로 끝난다.
        if (!wasExpanded) {
            categoryList.expandGroup(groupPosition, true);
        }
    }

    private void applySystemBarInsets(View root) {
        final int initialLeft = root.getPaddingLeft();
        final int initialTop = root.getPaddingTop();
        final int initialRight = root.getPaddingRight();
        final int initialBottom = root.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout()
            );

            view.setPadding(
                    initialLeft + bars.left,
                    initialTop + bars.top,
                    initialRight + bars.right,
                    initialBottom + bars.bottom
            );

            return insets;
        });

        root.post(() -> ViewCompat.requestApplyInsets(root));
    }
}
