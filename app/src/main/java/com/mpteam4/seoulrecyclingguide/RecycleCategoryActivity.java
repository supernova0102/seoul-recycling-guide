package com.mpteam4.seoulrecyclingguide;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ExpandableListAdapter;
import android.widget.ExpandableListView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.mpteam4.seoulrecyclingguide.adapter.RecycleGuideExpandableAdapter;
import com.mpteam4.seoulrecyclingguide.data.RecycleGuideRepository;
import com.mpteam4.seoulrecyclingguide.model.RecycleGroup;
import com.mpteam4.seoulrecyclingguide.model.RecycleGuide;

import org.json.JSONException;

import java.io.IOException;
import java.util.List;

/**
 * assets/data/recycle_guide.json 의 재활용 안내를 품목별 펼침 목록으로 보여주는 화면.
 */
public class RecycleCategoryActivity extends AppCompatActivity {

    private static final String TAG = "RecycleCategoryActivity";

    public static Intent createIntent(Context context) {
        return new Intent(context, RecycleCategoryActivity.class);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_recycle_category);

        View root = findViewById(R.id.recycleRoot);
        View buttonBack = findViewById(R.id.buttonBack);
        ExpandableListView categoryList = findViewById(R.id.listRecycleCategories);
        TextView subtitle = findViewById(R.id.textRecycleSubtitle);
        TextView message = findViewById(R.id.textRecycleError);

        applySystemBarInsets(root);
        buttonBack.setOnClickListener(view -> finish());

        showGuide(categoryList, subtitle, message);

    }

    /** 에셋 파일의 JSON을 읽어서 목록에 연결. */
    private void showGuide(ExpandableListView categoryList, TextView subtitle, TextView message) {
        try {
            RecycleGuide guide = RecycleGuideRepository.loadGuide(this);
            List<RecycleGroup> groups = RecycleGuideRepository.toGroups(guide);
            int detailCount = RecycleGuideRepository.countDetails(groups);

            categoryList.setAdapter(new RecycleGuideExpandableAdapter(this, groups));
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
