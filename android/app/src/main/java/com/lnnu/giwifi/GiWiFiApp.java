package com.lnnu.giwifi;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.lnnu.giwifi.data.Settings;

/** 进程入口：首帧前确定深浅色，避免启动时闪一下默认主题。 */
public class GiWiFiApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        AppCompatDelegate.setDefaultNightMode(
                nightModeOf(AppState.get(this).settings.themeMode));
    }

    public static int nightModeOf(String themeMode) {
        if (Settings.THEME_LIGHT.equals(themeMode)) return AppCompatDelegate.MODE_NIGHT_NO;
        if (Settings.THEME_DARK.equals(themeMode)) return AppCompatDelegate.MODE_NIGHT_YES;
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }
}
