package cn.paperfly.workbench;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.UserManager;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@SuppressLint({"PrivateApi", "BlockedPrivateApi"})
final class CloneApplications {
    private static final class Profile {
        final int id;
        final String name;
        Profile(int id, String name) { this.id = id; this.name = name; }
    }

    private final Context context;
    private final int ownerUser;

    CloneApplications(Context context, int ownerUser) {
        this.context = context;
        this.ownerUser = ownerUser;
    }

    Bundle applications() {
        Bundle result = new Bundle();
        ArrayList<String> components = new ArrayList<>(), labels = new ArrayList<>(), profiles = new ArrayList<>();
        ArrayList<Integer> users = new ArrayList<>(), freezeStates = new ArrayList<>();
        try {
            for (Profile profile : profiles()) {
                Set<String> packages = new HashSet<>();
                try {
                    for (ResolveInfo resolved : query(AppLaunchEntries.launcherIntent(), profile.id)) {
                        ActivityInfo info = resolved.activityInfo;
                        if (!AppLaunchEntries.isPublicEntry(info) || context.getPackageName().equals(info.packageName))
                            continue;
                        String label = AppLaunchEntries.label(context.getPackageManager(), info);
                        if (!packages.add(info.packageName + "\0" + label)) continue;
                        components.add(AppLaunchEntries.component(info).flattenToString());
                        labels.add(label);
                        profiles.add(profile.name);
                        users.add(profile.id);
                        freezeStates.add(AppLaunchEntries.freezeState(info));
                    }
                } catch (ReflectiveOperationException | RuntimeException unavailable) {
                    android.util.Log.w("WorkbenchLive", "Clone launcher query unavailable user=" + profile.id, unavailable);
                }
            }
            result.putBoolean("success", true);
            result.putStringArrayList("components", components);
            result.putStringArrayList("labels", labels);
            result.putStringArrayList("profiles", profiles);
            result.putIntegerArrayList("users", users);
            result.putIntegerArrayList("freeze_states", freezeStates);
        } catch (ReflectiveOperationException | RuntimeException error) {
            result.putString("detail", "无法读取分身应用");
            android.util.Log.w("WorkbenchLive", "Clone user query unavailable", error);
        }
        return result;
    }

    ActivityInfo find(ComponentName saved, int userId) {
        if (saved == null || !isCloneUser(userId)) return null;
        try {
            ActivityInfo fallback = null;
            for (ResolveInfo resolved : query(AppLaunchEntries.launcherIntent().setPackage(saved.getPackageName()), userId)) {
                ActivityInfo info = resolved.activityInfo;
                if (!AppLaunchEntries.isPublicEntry(info) || !saved.getPackageName().equals(info.packageName)) continue;
                if (saved.equals(AppLaunchEntries.component(info))) return info;
                if (fallback == null) fallback = info;
            }
            return fallback;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
    }

    boolean isCloneUser(int userId) {
        try {
            for (Profile profile : profiles()) if (profile.id == userId) return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        return false;
    }

    private List<Profile> profiles() throws ReflectiveOperationException {
        UserManager manager = context.getSystemService(UserManager.class);
        if (manager == null) return Collections.emptyList();
        Object value = manager.getClass().getMethod("getUsers").invoke(manager);
        if (!(value instanceof List)) return Collections.emptyList();
        List<Profile> result = new ArrayList<>();
        for (Object info : (List<?>) value) {
            int id = info.getClass().getField("id").getInt(info);
            int flags = info.getClass().getField("flags").getInt(info);
            String userType = optionalStringField(info, "userType");
            String rawName = optionalStringField(info, "name");
            int profileGroupId = optionalIntField(info, "profileGroupId", CloneUserPolicy.NO_PROFILE_GROUP_ID);
            if (!CloneUserPolicy.isClone(ownerUser, id, flags, userType, rawName, profileGroupId)) continue;
            result.add(new Profile(id, CloneUserPolicy.displayName(rawName)));
        }
        return result;
    }

    private static String optionalStringField(Object target, String fieldName) {
        try {
            Object value = target.getClass().getField(fieldName).get(target);
            return value == null ? null : value.toString();
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static int optionalIntField(Object target, String fieldName, int fallback) {
        try {
            return target.getClass().getField(fieldName).getInt(target);
        } catch (ReflectiveOperationException ignored) {
            return fallback;
        }
    }

    @SuppressWarnings("unchecked")
    private List<ResolveInfo> query(Intent intent, int userId) throws ReflectiveOperationException {
        PackageManager packages = context.getPackageManager();
        Method query = PackageManager.class.getMethod("queryIntentActivitiesAsUser", Intent.class, int.class, int.class);
        return (List<ResolveInfo>) query.invoke(packages, intent, PackageManager.MATCH_DISABLED_COMPONENTS, userId);
    }
}
