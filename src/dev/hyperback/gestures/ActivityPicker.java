package dev.hyperback.gestures;

import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

final class ActivityPicker {
    private record Item(String label,String value) {}

    private ActivityPicker() {}

    static void open(Context context,boolean pages,String saved,Consumer<String> save) {
        var manager = context.getPackageManager();
        var launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        var apps = new ArrayList<>(manager.queryIntentActivities(launcher,0));
        apps.sort(new ResolveInfo.DisplayNameComparator(manager));
        var seen = new java.util.HashSet<String>();
        List<Item> items = new ArrayList<>();
        for (var app : apps) {
            String pkg = app.activityInfo.packageName;
            if (app.activityInfo.exported && seen.add(pkg)) {
                items.add(new Item(app.loadLabel(manager)+"\n"+pkg,pkg));
            }
        }
        choose(context,"选择应用","搜索应用名或包名",items,
                pages ? () -> componentDialog(context,saved,save) : null,
                pkg -> {
                    if (pages) showPages(context,pkg,save);
                    else save.accept(pkg);
                });
    }

    private static void showPages(Context context,String pkg,Consumer<String> save) {
        var manager = context.getPackageManager();
        List<Item> pages = new ArrayList<>();
        try {
            var activities = manager.getPackageInfo(pkg,PackageManager.GET_ACTIVITIES).activities;
            if (activities != null) Arrays.stream(activities)
                    .filter(ShortcutActions::accessible)
                    .sorted(java.util.Comparator.comparing(a -> a.name))
                    .forEach(activity -> pages.add(new Item(activity.loadLabel(manager)+"\n"+activity.name,
                            new ComponentName(pkg,activity.name).flattenToShortString())));
        } catch (PackageManager.NameNotFoundException ignored) {}
        String partial = pkg+"/";
        choose(context,"选择应用内页面","搜索页面名或 Activity",pages,
                () -> componentDialog(context,partial,save),
                component -> componentDialog(context,component,save));
    }

    private static void choose(Context context,String title,String hint,List<Item> items,
                               Runnable manual,Consumer<String> selected) {
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context,20);
        content.setPadding(pad,0,pad,0);
        EditText search = new EditText(context);
        search.setSingleLine(true);
        search.setHint(hint);
        content.addView(search,new LinearLayout.LayoutParams(-1,-2));
        ListView list = new ListView(context);
        int maxHeight = Math.min(dp(context,320),context.getResources().getDisplayMetrics().heightPixels/3);
        content.addView(list,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,maxHeight));
        var adapter = new ArrayAdapter<String>(context,android.R.layout.simple_list_item_1);
        list.setAdapter(adapter);
        var filtered = new ArrayList<Item>();
        Consumer<String> update = input -> {
            String query = input.trim().toLowerCase(Locale.ROOT);
            filtered.clear();
            adapter.clear();
            for (Item item : items) {
                if (item.label.toLowerCase(Locale.ROOT).contains(query)) {
                    filtered.add(item);
                    adapter.add(item.label);
                }
            }
            if (filtered.isEmpty()) adapter.add(items.isEmpty() ? "没有可直接打开的页面" : "没有匹配结果");
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) { update.accept(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });
        update.accept("");
        AlertDialog.Builder builder = new AlertDialog.Builder(context).setTitle(title).setView(content)
                .setNegativeButton("取消",null);
        if (manual != null) builder.setNeutralButton("手动填写", (dialog,which) -> manual.run());
        AlertDialog dialog = builder.create();
        list.setOnItemClickListener((parent,view,position,id) -> {
            if (position >= filtered.size()) return;
            String value = filtered.get(position).value;
            dialog.dismiss();
            selected.accept(value);
        });
        dialog.setOnShowListener(ignored -> {
            var window = dialog.getWindow();
            if (window != null) window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        });
        dialog.show();
    }

    static void componentDialog(Context context,String initial,Consumer<String> save) {
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context,20);
        content.setPadding(pad,dp(context,4),pad,0);
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(512)});
        input.setHint("包名/.Activity 或 包名/完整类名");
        input.setText(initial);
        input.setSelection(input.length());
        content.addView(input,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle("应用内页面")
                .setMessage("可粘贴 MT 管理器中的完整组件，再预览或保存。")
                .setView(content).setNeutralButton("预览打开",null)
                .setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        dialog.show();
        Consumer<Boolean> act = preview -> {
            ComponentName component = parseComponent(input.getText().toString(),initial);
            if (component == null) {
                input.setError("请填写包名和 Activity，用 / 分隔");
                return;
            }
            String issue = componentIssue(context,component);
            if (issue != null) {
                input.setError(issue);
                return;
            }
            String target = component.flattenToShortString();
            if (!preview) {
                dialog.dismiss();
                save.accept(target);
            } else if (!ShortcutActions.launch(context,Bindings.APP_PAGE,target)) {
                Toast.makeText(context,"无法打开页面，请检查组件名和应用权限",Toast.LENGTH_SHORT).show();
            }
        };
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> act.accept(true));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> act.accept(false));
    }

    static String componentIssue(Context context,ComponentName component) {
        var manager = context.getPackageManager();
        try {
            return ShortcutActions.accessible(manager.getActivityInfo(component,0))
                    ? null : "此页面未向其他应用开放";
        } catch (PackageManager.NameNotFoundException ignored) {
            try {
                manager.getApplicationInfo(component.getPackageName(),0);
                return "此应用没有这个 Activity，请检查类名";
            } catch (PackageManager.NameNotFoundException notVisible) {
                // Android may resolve an explicit launch for a package hidden from queries.
                return null;
            }
        }
    }

    static ComponentName parseComponent(String text,String initial) {
        String clean = text.strip();
        String[] lines = clean.split("\\R");
        if (lines.length == 2) clean = lines[0].strip()+"/"+lines[1].strip();
        int separator = clean.indexOf('/');
        if (separator < 0 && initial.contains("/")) clean = initial.substring(0,initial.indexOf('/')+1)+clean;
        separator = clean.indexOf('/');
        if (separator <= 0 || clean.indexOf('/',separator+1) >= 0) return null;
        String pkg = clean.substring(0,separator).strip();
        String cls = clean.substring(separator+1).strip();
        if (!pkg.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")
                || !cls.matches("\\.?[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*")) return null;
        if (!cls.contains(".")) cls = "."+cls;
        return ComponentName.unflattenFromString(pkg+"/"+cls);
    }

    private static int dp(Context context,int value) {
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }
}
