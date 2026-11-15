package com.mpteam4.seoulrecyclingguide.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseExpandableListAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.mpteam4.seoulrecyclingguide.R;
import com.mpteam4.seoulrecyclingguide.model.RecycleCategory;
import com.mpteam4.seoulrecyclingguide.model.RecycleDetail;
import com.mpteam4.seoulrecyclingguide.model.RecycleDisposal;
import com.mpteam4.seoulrecyclingguide.model.RecycleGroup;
import com.mpteam4.seoulrecyclingguide.model.RegionArea;
import com.mpteam4.seoulrecyclingguide.model.RegionSchedule;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 재활용 안내 목록을 ExpandableListView 에 연결하는 어댑터.
 *
 * <p>그룹 = 품목(예: 금속캔), 자식 = 그 품목의 상세 안내 한 덩어리다.
 * 대분류(붙임 1 / 붙임 2) 제목은 해당 대분류의 첫 그룹 위에 한 번만 표시한다.</p>
 */
public class RecycleGuideExpandableAdapter extends BaseExpandableListAdapter {

    private static final int CHIP_SPACING_DP = 8;

    private final LayoutInflater inflater;
    private final Context context;
    private final List<RecycleGroup> groups;
    private final int chipSpacing;
    private RegionArea regionArea;
    private final Map<String, RegionSchedule> regionSchedules = new HashMap<>();

    public RecycleGuideExpandableAdapter(Context context, List<RecycleGroup> groups) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);
        this.groups = groups;
        this.chipSpacing = Math.round(
                CHIP_SPACING_DP * context.getResources().getDisplayMetrics().density);
    }

    public void setRegionData(RegionArea area, List<RegionSchedule> schedules) {
        regionArea = area;
        regionSchedules.clear();
        if (schedules != null) {
            for (RegionSchedule schedule : schedules) {
                regionSchedules.put(schedule.wasteType, schedule);
            }
        }
        notifyDataSetChanged();
    }

    @Override
    public int getGroupCount() {
        return groups.size();
    }

    @Override
    public int getChildrenCount(int groupPosition) {
        return groups.get(groupPosition).getCategory().getDetails().size();
    }

    @Override
    public RecycleGroup getGroup(int groupPosition) {
        return groups.get(groupPosition);
    }

    @Override
    public RecycleDetail getChild(int groupPosition, int childPosition) {
        return groups.get(groupPosition).getCategory().getDetails().get(childPosition);
    }

    @Override
    public long getGroupId(int groupPosition) {
        return groupPosition;
    }

    @Override
    public long getChildId(int groupPosition, int childPosition) {
        return childPosition;
    }

    @Override
    public boolean hasStableIds() {
        return true;
    }

    /** 자식 행은 누르지 않는다. (펼침 / 접힘만 그룹에서 처리) */
    @Override
    public boolean isChildSelectable(int groupPosition, int childPosition) {
        return false;
    }

    @Override
    public View getGroupView(
            int groupPosition,
            boolean isExpanded,
            View convertView,
            ViewGroup parent) {
        GroupHolder holder;

        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_recycle_group, parent, false);
            holder = new GroupHolder(convertView);
            convertView.setTag(holder);
        } else {
            holder = (GroupHolder) convertView.getTag();
        }

        RecycleGroup group = getGroup(groupPosition);
        RecycleCategory category = group.getCategory();

        boolean firstGroupOfSection = groupPosition == 0
                || getGroup(groupPosition - 1).getSectionIndex() != group.getSectionIndex();

        holder.sectionLabel.setVisibility(firstGroupOfSection ? View.VISIBLE : View.GONE);
        holder.sectionTitle.setVisibility(firstGroupOfSection ? View.VISIBLE : View.GONE);
        if (firstGroupOfSection) {
            holder.sectionLabel.setText(group.getSectionLabel());
            holder.sectionTitle.setText(group.getSectionTitle());
        }

        holder.icon.setText(category.getIcon());
        holder.title.setText(category.getTitle());

        String badge = category.getBadge();
        holder.badge.setVisibility(badge.isEmpty() ? View.GONE : View.VISIBLE);
        holder.badge.setText(badge);

        holder.count.setText(category.getDetails().size() + "개 안내");
        holder.toggle.setText(isExpanded ? "접기" : "펼치기");

        // 펼쳐진 그룹만 테두리를 진하게 표시한다.
        holder.card.setSelected(isExpanded);

        return convertView;
    }

    @Override
    public View getChildView(
            int groupPosition,
            int childPosition,
            boolean isLastChild,
            View convertView,
            ViewGroup parent) {
        ChildHolder holder;

        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_recycle_child, parent, false);
            holder = new ChildHolder(convertView);
            convertView.setTag(holder);
        } else {
            holder = (ChildHolder) convertView.getTag();
        }

        RecycleDetail detail = getChild(groupPosition, childPosition);

        String heading = detail.getHeading();
        holder.heading.setVisibility(heading.isEmpty() ? View.GONE : View.VISIBLE);
        holder.heading.setText(heading);

        String lines = toBulletText(detail.getLines());
        holder.lines.setVisibility(lines.isEmpty() ? View.GONE : View.VISIBLE);
        holder.lines.setText(lines);

        String notices = toNoticeText(detail.getNotices());
        holder.notices.setVisibility(notices.isEmpty() ? View.GONE : View.VISIBLE);
        holder.notices.setText(notices);

        bindDisposals(holder, detail.getDisposals());
        bindRegion(holder, detail);

        return convertView;
    }

    private void bindRegion(ChildHolder holder, RecycleDetail detail) {
        if (regionArea == null) {
            holder.regionPanel.setVisibility(View.GONE);
            return;
        }

        holder.regionPanel.setVisibility(View.VISIBLE);
        String type = detail.getRegionWasteType();
        if ("none".equals(type)) {
            holder.regionTitle.setText(R.string.category_region_separate_title);
            holder.regionBody.setText(R.string.category_region_separate_body);
            return;
        }

        int typeName = "general".equals(type)
                ? R.string.home_general : R.string.home_recycling;
        holder.regionTitle.setText(context.getString(
                R.string.category_region_schedule_title, context.getString(typeName)));
        RegionSchedule schedule = regionSchedules.get(type);
        if (schedule == null) {
            holder.regionBody.setText(R.string.category_region_schedule_missing);
            return;
        }

        StringBuilder body = new StringBuilder();
        body.append(schedule.weekdays.isEmpty()
                ? context.getString(R.string.region_weekdays_unknown)
                : context.getString(R.string.region_weekdays, schedule.weekdays));
        if (!schedule.start.isEmpty() && !schedule.end.isEmpty()) {
            body.append('\n').append(context.getString(R.string.region_time,
                    displayTime(schedule.start), displayTime(schedule.end)));
        }
        body.append('\n').append(schedule.method.isEmpty()
                ? context.getString(R.string.region_method_unknown) : schedule.method);
        if (hasValue(regionArea.place)) {
            body.append('\n').append(context.getString(R.string.region_place,
                    regionArea.place));
        }
        if (hasValue(regionArea.noCollection)) {
            body.append('\n').append(context.getString(R.string.category_region_exception,
                    regionArea.noCollection));
        }
        holder.regionBody.setText(body.toString());
    }

    private static String displayTime(String raw) {
        return "2400".equals(raw) ? "24:00" : raw;
    }

    private static boolean hasValue(String value) {
        return value != null && !value.trim().isEmpty()
                && !"없음".equals(value.trim())
                && !"null".equalsIgnoreCase(value.trim());
    }

    /** 배출 요령 칩을 개수만큼 만들어 채워 넣는다. */
    private void bindDisposals(ChildHolder holder, List<RecycleDisposal> disposals) {
        holder.disposalRow.removeAllViews();
        holder.disposalRow.setVisibility(disposals.isEmpty() ? View.GONE : View.VISIBLE);

        for (int index = 0; index < disposals.size(); index++) {
            RecycleDisposal disposal = disposals.get(index);
            View chip = inflater.inflate(R.layout.item_recycle_disposal, holder.disposalRow, false);

            TextView condition = chip.findViewById(R.id.textDisposalCondition);
            TextView method = chip.findViewById(R.id.textDisposalMethod);
            condition.setText(disposal.getCondition());
            method.setText(disposal.getMethod());

            if (index > 0) {
                ViewGroup.MarginLayoutParams params =
                        (ViewGroup.MarginLayoutParams) chip.getLayoutParams();
                params.setMarginStart(chipSpacing);
            }

            holder.disposalRow.addView(chip);
        }
    }

    /** 개조식 항목들을 "·  항목" 여러 줄로 합친다. */
    private static String toBulletText(List<String> lines) {
        StringBuilder text = new StringBuilder();

        for (int index = 0; index < lines.size(); index++) {
            if (index > 0) {
                text.append('\n');
            }
            text.append("·  ").append(lines.get(index));
        }

        return text.toString();
    }

    /** 참고 사항들을 "※ 항목" 여러 줄로 합친다. */
    private static String toNoticeText(List<String> notices) {
        StringBuilder text = new StringBuilder();

        for (int index = 0; index < notices.size(); index++) {
            if (index > 0) {
                text.append('\n');
            }
            text.append("※ ").append(notices.get(index));
        }

        return text.toString();
    }

    private static final class GroupHolder {
        final View card;
        final TextView sectionLabel;
        final TextView sectionTitle;
        final TextView icon;
        final TextView title;
        final TextView badge;
        final TextView count;
        final TextView toggle;

        GroupHolder(View root) {
            card = root.findViewById(R.id.cardCategory);
            sectionLabel = root.findViewById(R.id.textSectionLabel);
            sectionTitle = root.findViewById(R.id.textSectionTitle);
            icon = root.findViewById(R.id.textCategoryIcon);
            title = root.findViewById(R.id.textCategoryTitle);
            badge = root.findViewById(R.id.textCategoryBadge);
            count = root.findViewById(R.id.textDetailCount);
            toggle = root.findViewById(R.id.textToggle);
        }
    }

    private static final class ChildHolder {
        final TextView heading;
        final TextView lines;
        final TextView notices;
        final LinearLayout disposalRow;
        final View regionPanel;
        final TextView regionTitle;
        final TextView regionBody;

        ChildHolder(View root) {
            heading = root.findViewById(R.id.textDetailHeading);
            lines = root.findViewById(R.id.textDetailLines);
            notices = root.findViewById(R.id.textDetailNotices);
            disposalRow = root.findViewById(R.id.rowDisposal);
            regionPanel = root.findViewById(R.id.panelDetailRegion);
            regionTitle = root.findViewById(R.id.textDetailRegionTitle);
            regionBody = root.findViewById(R.id.textDetailRegionBody);
        }
    }
}
