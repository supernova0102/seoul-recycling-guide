package com.mpteam4.seoulrecyclingguide.data;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.mpteam4.seoulrecyclingguide.model.DisposalCalendar.Entry;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Opens the bundled timetable as a read-only reference, separate from user settings. */
public final class AlarmScheduleRepository implements AutoCloseable {
    private final SQLiteDatabase database;

    public static final class Category {
        public final String id;
        public final String name;
        public final String basis;
        public final String remarks;

        Category(String id, String name, String basis, String remarks) {
            this.id = id;
            this.name = name;
            this.basis = basis;
            this.remarks = remarks;
        }
    }

    public AlarmScheduleRepository(Context context) throws IOException {
        File reference = prepareReference(context.getApplicationContext());
        database = SQLiteDatabase.openDatabase(reference.getAbsolutePath(), null,
                SQLiteDatabase.OPEN_READONLY);
    }

    private static synchronized File prepareReference(Context context) throws IOException {
        byte[] bytes;
        try (InputStream input = context.getAssets().open("alarm_schedule.db");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = input.read(buffer)) != -1) output.write(buffer, 0, length);
            bytes = output.toByteArray();
        }
        StringBuilder hash = new StringBuilder();
        try {
            for (byte value : MessageDigest.getInstance("SHA-256").digest(bytes)) {
                hash.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            }
        } catch (NoSuchAlgorithmException error) {
            throw new IOException("SHA-256 unavailable", error);
        }
        // A changed asset gets a new filename; it cannot overwrite an open database.
        File reference = new File(context.getCacheDir(), "alarm-reference-" + hash + ".db");
        if (!reference.exists() || reference.length() != bytes.length) {
            try (FileOutputStream output = new FileOutputStream(reference)) {
                output.write(bytes);
            }
        }
        return reference;
    }

    public List<Category> categories() {
        List<Category> categories = new ArrayList<>();
        try (Cursor cursor = database.rawQuery("SELECT id, name, schedule_basis, remarks "
                + "FROM category ORDER BY CASE schedule_basis WHEN 'regional_type' THEN 0 "
                + "WHEN 'regional_group' THEN 1 ELSE 2 END, "
                + "CASE id WHEN 'general' THEN 0 WHEN 'food' THEN 1 "
                + "WHEN 'recycling' THEN 2 WHEN 'bulk' THEN 3 ELSE 4 END, id", null)) {
            while (cursor.moveToNext()) categories.add(new Category(
                    cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3)));
        }
        return categories;
    }

    public List<Entry> schedules(String regionId, Set<String> categoryIds) {
        List<Entry> entries = new ArrayList<>();
        if (regionId == null || categoryIds.isEmpty()) return entries;
        List<String> arguments = new ArrayList<>();
        arguments.add(regionId);
        StringBuilder placeholders = new StringBuilder();
        for (String id : categoryIds) {
            if (placeholders.length() > 0) placeholders.append(',');
            placeholders.append('?');
            arguments.add(id);
        }
        try (Cursor cursor = database.rawQuery("SELECT category_id, category_name, iso_weekday, "
                + "start_minute, end_minute, end_day_offset, requires_category_confirmation, source_date "
                + "FROM alarm_schedule WHERE region_id = ? AND can_schedule = 1 "
                + "AND category_id IN (" + placeholders + ") ORDER BY iso_weekday, start_minute, category_id",
                arguments.toArray(new String[0]))) {
            while (cursor.moveToNext()) entries.add(new Entry(
                    cursor.getString(0), cursor.getString(1), cursor.getInt(2),
                    cursor.getInt(3), cursor.getInt(4), cursor.getInt(5),
                    cursor.getInt(6) == 1, cursor.getString(7)));
        }
        return entries;
    }

    @Override
    public void close() {
        database.close();
    }
}
