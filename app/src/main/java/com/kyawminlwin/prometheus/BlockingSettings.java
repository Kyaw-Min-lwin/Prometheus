package com.kyawminlwin.prometheus;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Telephony;
import android.provider.Settings;
import android.telecom.TelecomManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

final class BlockingSettings {
    static final String CHROME = "com.android.chrome";
    static final String SECOND_APP = "second_app";
    static final String LAST_PACKAGE = "last_package";
    static final String LAST_SUCCESS = "last_success";
    static final String CHROME_REMAINING_MS = "chrome_remaining_ms";

    private BlockingSettings() {}

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("blocking", Context.MODE_PRIVATE);
    }

    static Set<String> protectedPackages(Context context) {
        Set<String> packages = new HashSet<>(Arrays.asList(
                context.getPackageName(), "android", "com.android.settings",
                "com.android.systemui", "com.android.phone", "com.android.server.telecom",
                "com.android.dialer", "com.google.android.dialer", "com.samsung.android.dialer",
                "com.samsung.android.incallui", "com.samsung.android.app.contacts",
                "com.samsung.android.messaging", "com.google.android.apps.messaging",
                "com.whatsapp", "com.whatsapp.w4b", "com.android.emergency",
                "com.samsung.android.emergency", "com.samsung.android.emergencylauncher"
        ));
        TelecomManager telecom = context.getSystemService(TelecomManager.class);
        if (telecom != null) {
            packages.add(telecom.getDefaultDialerPackage());
        }
        packages.add(Telephony.Sms.getDefaultSmsPackage(context));
        packages.add(keyboard(context));
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo activity : context.getPackageManager().queryIntentActivities(home, 0)) {
            packages.add(activity.activityInfo.packageName);
        }
        return packages;
    }

    static String keyboard(Context context) {
        String setting = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        ComponentName component = setting == null ? null : ComponentName.unflattenFromString(setting);
        return component == null ? null : component.getPackageName();
    }

    static String appLabel(Context context, String packageName) {
        PackageManager packages = context.getPackageManager();
        try {
            return packages.getApplicationLabel(packages.getApplicationInfo(packageName, 0))
                    .toString();
        } catch (PackageManager.NameNotFoundException unavailable) {
            return packageName;
        }
    }
}
