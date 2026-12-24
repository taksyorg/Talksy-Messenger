package com.talksy.messenger.calls;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import com.talksy.messenger.R;
import com.talksy.messenger.ui.GroupCallActivity;

/** Держит процесс живым, пока идёт групповой звонок (уведомление «Групповой звонок · вернуться»). */
public class GroupCallService extends Service {
    private static final String CHANNEL = "talksy_group_call";
    private static final int ID = 2003;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        GroupCallSession s = GroupCallSession.current();
        if (s == null) { stopSelf(); return START_NOT_STICKY; }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, getString(R.string.gc_notif_channel), NotificationManager.IMPORTANCE_LOW));
        Intent open = new Intent(this, GroupCallActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        int pf = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        Notification n = new NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_logo)
                .setContentTitle(getString(R.string.gc_notif_title)).setContentText(s.groupName)
                .setContentIntent(PendingIntent.getActivity(this, 0, open, pf)).setOngoing(true).setUsesChronometer(true)
                .setWhen(s.startedAtMs).setCategory(NotificationCompat.CATEGORY_CALL).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        else startForeground(ID, n);
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        stopForeground(true);
        super.onDestroy();
    }
}
