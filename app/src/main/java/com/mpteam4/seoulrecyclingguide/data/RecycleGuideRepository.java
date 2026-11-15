package com.mpteam4.seoulrecyclingguide.data;

import android.content.Context;

import com.mpteam4.seoulrecyclingguide.model.RecycleCategory;
import com.mpteam4.seoulrecyclingguide.model.RecycleDetail;
import com.mpteam4.seoulrecyclingguide.model.RecycleDisposal;
import com.mpteam4.seoulrecyclingguide.model.RecycleGuide;
import com.mpteam4.seoulrecyclingguide.model.RecycleGroup;
import com.mpteam4.seoulrecyclingguide.model.RecycleSection;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * assets/data/recycle_guide.json 을 읽어서 화면용 모델로 바꿔 주는 저장소.
 *
 * <p>회전 등으로 활동이 다시 만들어지면 자산 파일을 다시 읽는 대신
 * 메모리에 남겨 둔 데이터를 재사용한다.</p>
 */
public final class RecycleGuideRepository {

    private static final String ASSET_PATH = "data/recycle_guide.json";

    private static final Object LOCK = new Object();

    private static RecycleGuide cachedGuide;

    private RecycleGuideRepository() {
    }

    /**
     * 안내 데이터를 반환한다. 자산 파일이 없거나 형식이 잘못된 경우 예외가 발생한다.
     */
    public static RecycleGuide loadGuide(Context context) throws IOException, JSONException {
        synchronized (LOCK) {
            if (cachedGuide == null) {
                cachedGuide = parse(readAsset(context));
            }
            return cachedGuide;
        }
    }

    /**
     * 대분류 / 품목으로 계층화된 데이터를 ExpandableListView 가 쓰는 1 차원 그룹 목록으로 편다.
     */
    public static List<RecycleGroup> toGroups(RecycleGuide guide) {
        List<RecycleGroup> groups = new ArrayList<>();
        List<RecycleSection> sections = guide.getSections();

        for (int sectionIndex = 0; sectionIndex < sections.size(); sectionIndex++) {
            RecycleSection section = sections.get(sectionIndex);
            for (RecycleCategory category : section.getCategories()) {
                groups.add(new RecycleGroup(sectionIndex, section, category));
            }
        }

        return groups;
    }

    /** 화면 부제에 표시할 "안내 N개" 값. */
    public static int countDetails(List<RecycleGroup> groups) {
        int total = 0;

        for (RecycleGroup group : groups) {
            total += group.getCategory().getDetails().size();
        }

        return total;
    }

    private static RecycleGuide parse(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        JSONArray sectionArray = root.optJSONArray("sections");
        List<RecycleSection> sections = new ArrayList<>();

        if (sectionArray != null) {
            for (int index = 0; index < sectionArray.length(); index++) {
                sections.add(parseSection(sectionArray.getJSONObject(index)));
            }
        }

        return new RecycleGuide(root.optString("version"), root.optString("title"), sections);
    }

    private static RecycleSection parseSection(JSONObject json) throws JSONException {
        JSONArray categoryArray = json.optJSONArray("categories");
        List<RecycleCategory> categories = new ArrayList<>();

        if (categoryArray != null) {
            for (int index = 0; index < categoryArray.length(); index++) {
                categories.add(parseCategory(categoryArray.getJSONObject(index)));
            }
        }

        return new RecycleSection(
                json.optString("id"),
                json.optString("label"),
                json.optString("title"),
                categories);
    }

    private static RecycleCategory parseCategory(JSONObject json) throws JSONException {
        JSONArray detailArray = json.optJSONArray("details");
        List<RecycleDetail> details = new ArrayList<>();

        if (detailArray != null) {
            for (int index = 0; index < detailArray.length(); index++) {
                details.add(parseDetail(detailArray.getJSONObject(index)));
            }
        }

        // 데이터가 비어 있어도 그룹은 항상 펼칠 수 있도록 빈 안내 한 개를 넣어 둔다.
        if (details.isEmpty()) {
            details.add(new RecycleDetail("등록된 안내가 없어요", null, null, null, "none"));
        }

        return new RecycleCategory(
                json.optString("id"),
                json.optString("icon"),
                json.optString("title"),
                json.optString("badge"),
                details);
    }

    private static RecycleDetail parseDetail(JSONObject json) throws JSONException {
        String regionWasteType = json.getString("region_waste_type");
        if (!"general".equals(regionWasteType)
                && !"recycling".equals(regionWasteType)
                && !"none".equals(regionWasteType)) {
            throw new JSONException("Unknown region_waste_type: " + regionWasteType);
        }
        return new RecycleDetail(
                json.optString("heading"),
                toStringList(json.optJSONArray("lines")),
                toStringList(json.optJSONArray("notices")),
                toDisposalList(json.optJSONArray("disposals")),
                regionWasteType);
    }

    private static List<String> toStringList(JSONArray array) {
        if (array == null) {
            return Collections.emptyList();
        }

        List<String> values = new ArrayList<>(array.length());
        for (int index = 0; index < array.length(); index++) {
            String value = array.optString(index, "").trim();
            if (!value.isEmpty()) {
                values.add(value);
            }
        }

        return values;
    }

    private static List<RecycleDisposal> toDisposalList(JSONArray array) {
        if (array == null) {
            return Collections.emptyList();
        }

        List<RecycleDisposal> disposals = new ArrayList<>(array.length());
        for (int index = 0; index < array.length(); index++) {
            Object raw = array.opt(index);
            RecycleDisposal disposal;

            if (raw instanceof JSONObject) {
                JSONObject json = (JSONObject) raw;
                disposal = new RecycleDisposal(json.optString("when"), json.optString("method"));
            } else {
                // "종량제봉투" 처럼 문자열 하나로 적는 표기도 허용한다.
                disposal = new RecycleDisposal(null, String.valueOf(raw));
            }

            if (!disposal.isEmpty()) {
                disposals.add(disposal);
            }
        }

        return disposals;
    }

    private static String readAsset(Context context) throws IOException {
        InputStream stream = context.getAssets().open(ASSET_PATH);
        StringBuilder text = new StringBuilder();

        try (BufferedReader reader =
                     new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (text.length() > 0) {
                    text.append('\n');
                }
                text.append(line);
            }
        }

        return text.toString();
    }
}
