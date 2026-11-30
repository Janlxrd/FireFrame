package com.fireframe.home;

import android.service.notification.NotificationListenerService;

// Does nothing itself. Android only lets an app read other apps' media sessions (for the
// "now playing" line on the home screen) while it has an enabled notification listener.
// Turned on by fireframe.sh install, off by fireframe.sh undo.
public class NowPlaying extends NotificationListenerService {
}
