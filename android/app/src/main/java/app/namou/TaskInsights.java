package app.namou;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class TaskInsights {
    static List<JSONObject> pending(Context c) {
        List<JSONObject> result = new ArrayList<>();
        try {
            JSONArray tasks = new JSONArray(Reminders.prefs(c).getString("tasks:" + LocalDate.now(), "[]"));
            for (int i=0;i<tasks.length();i++) {
                JSONObject task = tasks.optJSONObject(i);
                if (task != null && !task.optBoolean("done")) result.add(task);
            }
            result.sort(Comparator.<JSONObject>comparingInt(t -> t.optBoolean("priority") ? 0 : 1)
                .thenComparing(t -> t.optString("time").isEmpty() ? "99:99" : t.optString("time")));
        } catch (Exception ignored) {}
        return result;
    }
    private TaskInsights() {}
}
