package app.namou;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String channel = intent.getStringExtra("channel");
        if ("maintenance".equals(channel)) {
            TaskWidget.updateAll(context);
            Reminders.rebuild(context);
            PrayerRefreshJob.enqueue(context);
        } else if ("focus".equals(channel)) {
            Reminders.endFocus(context);
            Reminders.rebuild(context);
        } else if (Reminders.STUDY.equals(channel)) {
            if (StudyStore.finishIfDue(context))
                Reminders.notifyUser(context, "study-end", Reminders.STUDY, "اكتملت جلسة الدراسة", "أضيفت نجومك إلى رصيدك.");
            Reminders.rebuild(context);
        } else if (channel != null) {
            Reminders.notifyUser(context, intent.getStringExtra("id"), channel,
                intent.getStringExtra("title"), intent.getStringExtra("body"));
        } else {
            if (Reminders.prefs(context).getLong("focusEnd", 0) <= System.currentTimeMillis())
                Reminders.endFocus(context);
            Reminders.rebuild(context);
            PrayerRefreshJob.enqueue(context);
        }
    }
}
