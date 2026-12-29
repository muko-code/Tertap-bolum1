package com.tertap.app.writer;

import com.tertap.app.R;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import java.util.*;

/** Local drawer order and membership. An absent assignment always means Diğer. */
final class Shelves {
    static final String OTHER = "other";
    private static final String ORDER = "shelfOrder";
    private static final String MEMBER = "shelfFor:";
    private final SharedPreferences prefs;
    private final LinkedHashMap<String, String> names = new LinkedHashMap<>();
    String open;

    private final String otherLabel;

    Shelves(Context context) {
        prefs = context.getSharedPreferences("writer", Context.MODE_PRIVATE);
        otherLabel = context.getString(R.string.other);
        for (String id : prefs.getString(ORDER, "").split(",")) {
            String name = prefs.getString("shelfName:" + id, null);
            if (name != null) names.put(id, name);
        }
        open = names.isEmpty() ? OTHER : names.keySet().iterator().next();
    }

    List<String> ids() {
        List<String> ids = new ArrayList<>(names.keySet());
        ids.add(OTHER);
        return ids;
    }

    String name(String id) {
        return OTHER.equals(id) ? otherLabel : names.get(id);
    }

    String find(String name) {
        String key = WriterActivity.normalize(name);
        if (key.equals("diger") || key.equals("other")) return OTHER;
        for (String id : ids()) {
            if (WriterActivity.normalize(name(id)).equals(key)) return id;
        }
        return null;
    }

    String shelfOf(Book book) {
        String id = prefs.getString(MEMBER + book.id, OTHER);
        return names.containsKey(id) ? id : OTHER;
    }

    void create(String name) {
        String id = UUID.randomUUID().toString();
        names.put(id, name);
        open = id;
        prefs.edit().putString("shelfName:" + id, name)
            .putString(ORDER, TextUtils.join(",", names.keySet())).apply();
    }

    boolean rename(String id, String name) {
        if (!names.containsKey(id) || name.isEmpty() || name.contains("/") || name.contains(">")) return false;
        String existing = find(name);
        if (existing != null && !existing.equals(id)) return false;
        names.put(id, name);
        prefs.edit().putString("shelfName:" + id, name).apply();
        return true;
    }

    void assign(Book book, String id) {
        prefs.edit().putString(MEMBER + book.id, OTHER.equals(id) ? null : id).apply();
        open = id;
    }

    void remove(String id) {
        if (names.remove(id) == null) return;
        SharedPreferences.Editor edit = prefs.edit().remove("shelfName:" + id)
            .putString(ORDER, TextUtils.join(",", names.keySet()));
        for (Map.Entry<String, ?> item : prefs.getAll().entrySet()) {
            if (item.getKey().startsWith(MEMBER) && id.equals(item.getValue())) edit.remove(item.getKey());
        }
        edit.apply();
        if (id.equals(open) || names.isEmpty()) open = OTHER;
    }

    void forget(Book book) {
        prefs.edit().remove(MEMBER + book.id).remove("wordGoal:" + book.id)
            .remove(A5Preferences.key(book.id)).apply();
    }
}
