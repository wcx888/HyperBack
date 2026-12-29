package com.backpad.pad;

import android.content.Intent;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
public class MainActivity extends Activity {

    private static final String PREFS = "backpad";
    private static final String REAR_EDITOR_RATIO = "rear_editor_ratio";
    private enum Page { HOME, PROFILES, DETAIL, DIAGNOSTICS }
    private Page page = Page.HOME;
    private static final int BACKGROUND = 0xfff6f6f8;
    private static final int SURFACE = 0xffffffff;
    private static final int INK = 0xff17171a;
    private static final int MUTED = 0xff696970;
    private static final int ACCENT = 0xff1765da;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private SharedPreferences sp;
    private MappingEngine engine;
    private final java.util.concurrent.ExecutorService commands = MappingEngine.commands;
    private View applyRow;
    private final Runnable observer = () -> {
        if (applyRow != null) applyRow.setVisibility(engine.changed() && engine.activeTarget()!=null ? View.VISIBLE : View.GONE);
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        sp = getSharedPreferences(PREFS,MODE_PRIVATE);
        engine = new MappingEngine(this);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        getWindow().getDecorView().setSystemUiVisibility(0x2010);
        if (Profiles.active(this)==null) {
            java.util.List<Profiles.P> all = Profiles.all(this);
            if (all.isEmpty()) {
                float[] old = Prefs.loadDstPx(this);
                if (old == null) old = new float[]{sp.getFloat("dpx_l",0),sp.getFloat("dpx_t",0),sp.getFloat("dpx_r",0),sp.getFloat("dpx_b",0)};
                Profiles.P p = new Profiles.P("默认配置","",old[0],old[1],old[2],old[3]);
                p.id="default";
                all.add(p);
                Profiles.saveAll(this, all);
            }
            sp.edit().putInt(Profiles.KEY_ACTIVE,0).apply();
        }
        sp.edit().putBoolean("orientation_"+Prefs.profileId(this),Prefs.landscape(this)).apply();
        if (state!=null) page=Page.valueOf(state.getString("page","HOME"));
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("page",page.name());
    }
    @Override protected void onResume() {
        super.onResume();
        if (page==Page.DETAIL) openFolder();
        else if (page==Page.PROFILES) showFolders();
        else if (page==Page.DIAGNOSTICS) showDiagnostics();
        else showHome();
        MappingEngine.listen(observer);
        engine.check();
    }
    @Override protected void onPause() {
        MappingEngine.forget(observer);
        super.onPause();
    }
    @Override public void onBackPressed() {
        if (page==Page.HOME) finish(); else showHome();
    }

    private LinearLayout group(LinearLayout body,String title) {
        if (title!=null) body.addView(sectionLabel(title));
        LinearLayout card=box(SURFACE);
        card.setPadding(dp(4),dp(4),dp(4),dp(4));
        body.addView(card,block());
        return card;
    }
    private LinearLayout row(LinearLayout card,String name,String hint,String end,Runnable click) {
        LinearLayout line=new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(16),dp(11),dp(14),dp(11));
        line.setMinimumHeight(dp(hint.isEmpty()?54:66));
        LinearLayout text=new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(name,16,INK,false));
        if (!hint.isEmpty()) {
            TextView sub=label(hint,14,MUTED,false);
            sub.setPadding(0,dp(3),0,0);
            text.addView(sub);
        }
        line.addView(text,weight());
        if (!end.isEmpty()) {
            boolean arrow="›".equals(end);
            TextView tail=label(end,arrow?24:15,arrow?0xff999ca4:ACCENT,false);
            tail.setPadding(dp(8),0,0,0);
            line.addView(tail);
        }
        if (click!=null) {
            line.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x101765da),null,panel(-1,-1,16)));
            line.setOnClickListener(v -> click.run());
        }
        card.addView(line);
        return line;
    }

    private void session(LinearLayout body) {
        LinearLayout card=group(body,null);
        card.addView(new MappingControls(this,false));
        applyRow=row(card,"应用当前修改","将重新启动映射","应用",() -> engine.execute(true,null));
        observer.run();
    }
    private String size(float[] r) {
        if (r==null) return "未设置";
        int w=Math.round(r[2]-r[0]), h=Math.round(r[3]-r[1]);
        return (w*h==2608*1200?"全屏 · ":"")+w+" × "+h+" px";
    }
    private void showHome() {
        LinearLayout body=pageContent(Page.HOME,"背屏触控映射","");
        session(body);
        LinearLayout selected=group(body,"当前配置");
        row(selected,engine.name(),(Prefs.landscape(this)?"横屏":"竖屏")+
                (Stick.enabled(this)?" · 固定摇杆":" · 区域映射")+" · "+engine.sensitivity()+"%","切换",this::showFolders);
        LinearLayout targets=group(body,"映射区域");
        LinearLayout rear=row(targets,"背屏触控区",rearRegionSummary()+" · 共用","›",() -> openArea(true,false));
        TargetPreview source=new TargetPreview(this);
        source.rear(Prefs.loadRearInput(this));
        rear.addView(source,1,new LinearLayout.LayoutParams(dp(98),dp(58)));
        LinearLayout dest=row(targets,"主屏目标区",size(engine.activeTarget()),"›",this::openFolder);
        TargetPreview preview=new TargetPreview(this);
        preview.update(Prefs.landscape(this),engine.activeTarget(),Stick.enabled(this));
        dest.addView(preview,1,new LinearLayout.LayoutParams(dp(98),dp(58)));
        if (Profiles.isGame(this)) row(targets,"打开王者荣耀","先应用当前配置并开启映射","›",this::launchGame);
        LinearLayout options=group(body,"快捷操作");
        row(options,"新建配置","自定义选区或使用王者荣耀预设","›",this::newProfile);
        LinearLayout tile=row(options,"添加到控制中心","下拉状态栏，一键开关背屏映射","›",this::addTile);
        android.widget.ImageView icon=new android.widget.ImageView(this);
        icon.setImageResource(dev.hyperback.gestures.R.drawable.backpad_tile);
        icon.setColorFilter(ACCENT);
        tile.addView(icon,1,new LinearLayout.LayoutParams(dp(26),dp(26)));
        row(options,"连接与诊断","权限检查、方向校准与恢复背屏","›",this::showDiagnostics);
        body.addView(label("使用前请先停止独立版 BackPad 的映射。",13,MUTED,false),block());
    }
    private void launchGame() {
        java.util.function.Consumer<Boolean> launch=ok -> {
            if (!ok || isFinishing() || isDestroyed()) return;
            Intent game=getPackageManager().getLaunchIntentForPackage("com.tencent.tmgp.sgame");
            try { if (game!=null) startActivity(game); else toast("未找到王者荣耀"); }
            catch (RuntimeException e) { toast("请手动打开王者荣耀"); }
        };
        if (MappingEngine.running && !engine.changed()) launch.accept(true); else engine.execute(true,launch);
    }
    private void addTile() {
        if (android.os.Build.VERSION.SDK_INT>=33) {
            try {
                getSystemService(android.app.StatusBarManager.class).requestAddTileService(
                    new android.content.ComponentName(this,MappingTile.class),"背屏映射",
                    android.graphics.drawable.Icon.createWithResource(this,dev.hyperback.gestures.R.drawable.backpad_tile),
                    getMainExecutor(),result -> toast(result==android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED?"已添加背屏映射":result==android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED?"背屏映射已在控制中心":"可在控制中心编辑页添加背屏映射"));
                return;
            } catch (RuntimeException ignored) { }
        }
        toast("请在控制中心编辑页添加背屏映射");
    }
    private void showFolders() {
        LinearLayout body=pageContent(Page.PROFILES,"选择配置","点选配置即可切换。映射运行时，点「应用」后生效。");
        LinearLayout list=group(body,"我的配置");
        java.util.List<Profiles.P> all=Profiles.all(this);
        for (int i=0;i<all.size();i++) {
            int index=i;
            Profiles.P p=all.get(i);
            boolean land=sp.getBoolean("orientation_"+p.id,true);
            String key="profile_"+p.id+(land?"_land_":"_port_");
            boolean stick=sp.getBoolean(key+"stick_enabled",false);
            float[] r=sp.getBoolean(key+"hasDstPx",false)?
                    new float[]{sp.getFloat(key+"dpx_l",0),sp.getFloat(key+"dpx_t",0),sp.getFloat(key+"dpx_r",0),sp.getFloat(key+"dpx_b",0)}
                    : land && p.r>p.l?p.rect():null;
            row(list,p.name,(land?"横屏":"竖屏")+" · "+(stick?"固定摇杆":size(r)),
                i==Profiles.activeIndex(this)?"✓ 已选":"",() -> {
                    Profiles.setActive(this,index);
                    MappingEngine.refresh();
                    showHome();
                });
        }
        LinearLayout edit=group(body,null);
        row(edit,"新建配置","","＋",this::newProfile);
        row(edit,"编辑当前配置",engine.name(),"›",this::openFolder);
        row(edit,"重命名","","›",() -> nameDialog(false));
        if (all.size()>1) row(edit,"删除当前配置","","›",this::removeProfile);
    }
    private void removeProfile() {
        if (MappingEngine.busy || MappingEngine.running || engine.pending()) {toast("请先停止映射");return;}
        new android.app.AlertDialog.Builder(this,dev.hyperback.gestures.R.style.MappingDialog).setTitle("删除「"+engine.name()+"」？")
                .setMessage("横屏和竖屏设置将一起删除，共用的背屏触控区会保留。")
                .setNegativeButton("取消",null).setPositiveButton("删除",(d,w) -> {
                    java.util.List<Profiles.P> list=Profiles.all(this);
                    if (list.size()<2 || MappingEngine.busy || engine.pending()) return;
                    Profiles.P removed=list.remove(Profiles.activeIndex(this));
                    clearProfileSettings(removed.id);
                    Profiles.saveAll(this,list);
                    Profiles.setActive(this,0);
                    showFolders();
                }).show();
    }
    private void newProfile() {
        new android.app.AlertDialog.Builder(this,dev.hyperback.gestures.R.style.MappingDialog).setTitle("新建配置")
            .setItems(new String[]{"自定义配置","王者荣耀 · 左上角小地图","王者荣耀 · 固定摇杆"},(d,i) -> {
                if (i==0) { nameDialog(true); return; }
                Profiles.selectGame(this,i==2);
                Stick.enable(this,i==2);
                openFolder();
            }).setNegativeButton("取消",null).show();
    }
    private void nameDialog(boolean create) {
        android.widget.EditText input=textEdit("配置名称");
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        if (!create) { input.setText(engine.name()); input.selectAll(); }
        FrameLayout holder=new FrameLayout(this);
        holder.setPadding(dp(22),dp(10),dp(22),dp(4));
        holder.addView(input);
        android.app.AlertDialog dlg=new android.app.AlertDialog.Builder(this,dev.hyperback.gestures.R.style.MappingDialog).setTitle(create?"新建配置":"重命名")
                .setView(holder).setPositiveButton(create?"创建并编辑":"保存",null)
                .setNegativeButton("取消",null).create();
        dlg.setOnShowListener(d -> dlg.getButton(-1).setOnClickListener(v -> {
            String name=input.getText().toString().trim();
            if (name.isEmpty()) {input.setError("请输入名称");return;}
            java.util.List<Profiles.P> list=Profiles.all(this);
            int index=create?list.size():Profiles.activeIndex(this);
            for (int i=0;i<list.size();i++) if (i!=index && name.equals(list.get(i).name)) {
                input.setError("已有同名配置");return;
            }
            if (create) list.add(new Profiles.P(name,"",0,0,0,0)); else list.get(index).name=name;
            Profiles.saveAll(this,list);
            Profiles.setActive(this,index);
            dlg.dismiss();
            if (create) openFolder(); else showFolders();
        }));
        dlg.show();
    }
    private void tabs(LinearLayout card,String first,String second,boolean chooseSecond,java.util.function.Consumer<Boolean> select) {
        LinearLayout line=new LinearLayout(this);
        line.setBackground(panel(0xfff0f1f5,0xfff0f1f5,15));
        line.setPadding(dp(4),dp(4),dp(4),dp(4));
        for (int i=0;i<2;i++) {
            boolean right=i==1, selected=right==chooseSecond;
            TextView tab=label(right?second:first,15,selected?ACCENT:MUTED,selected);
            tab.setGravity(Gravity.CENTER);
            tab.setMinimumHeight(dp(44));
            tab.setSelected(selected);
            if (selected) tab.setBackground(panel(SURFACE,SURFACE,12));
            tab.setOnClickListener(v -> { if (!selected) select.accept(right); });
            line.addView(tab,weight());
        }
        LinearLayout.LayoutParams lp=block();
        lp.setMargins(dp(10),dp(8),dp(10),dp(8));
        card.addView(line,lp);
    }
    void openFolder() {
        boolean land=Prefs.landscape(this), stick=Stick.enabled(this);
        LinearLayout body=pageContent(Page.DETAIL,engine.name(),"");
        session(body);
        LinearLayout options=group(body,"屏幕方向与映射方式");
        tabs(options,"横屏","竖屏",!land,port -> {
            sp.edit().putBoolean("orientation_"+Prefs.profileId(this),!port).putBoolean("editLandscape",!port).apply();
            openFolder();
        });
        tabs(options,"区域映射","固定摇杆",stick,on -> {Stick.enable(this,on);openFolder();});
        LinearLayout dest=group(body,"主屏目标区");
        TargetPreview image=new TargetPreview(this);
        image.update(land,engine.activeTarget(),stick);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        image.setContentDescription(stick?"编辑摇杆位置":"编辑主屏目标区");
        image.setOnClickListener(v -> { if (stick) editStick(); else openArea(false,false); });
        dest.addView(image,new LinearLayout.LayoutParams(-1,dp(land?148:180)));
        Stick joystick=Stick.load(this);
        if (stick) {
            row(dest,"摇杆位置","圆心 "+joystick.x+"，"+joystick.y+" · 半径 "+joystick.radius+" px","›",this::editStick);
            row(dest,"恢复默认摇杆","","›",() -> {Stick.initial(land).save(this);openFolder();});
        } else {
            row(dest,"调整选区",size(engine.activeTarget()),"›",() -> openArea(false,false));
            row(dest,"映射到整个主屏",land?"2608 × 1200 px":"1200 × 2608 px","›",() -> openArea(false,true));
            row(dest,"输入精确坐标","","›",this::editTarget);
        }
        row(dest,"在应用上框选","切到目标应用，点悬浮球对齐位置","›",this::overlay);
        LinearLayout params=group(body,"触控");
        row(params,"背屏触控区",rearRegionSummary()+" · 所有配置共用","›",() -> openArea(true,false));
        String key=engine.sensitivityKey();
        slider(params,"灵敏度",20,300,engine.sensitivity(),"%",n -> sp.edit().putInt(key,n).apply());
        if (stick) slider(params,"中心死区",0,48,joystick.dead," px",n ->
                new Stick(joystick.x,joystick.y,joystick.radius,n).save(this));
        if (Profiles.isGame(this)) row(group(body,null),"开启映射并打开王者荣耀","","›",this::launchGame);
    }
    private void slider(LinearLayout card,String title,int min,int max,int value,String unit,java.util.function.IntConsumer save) {
        LinearLayout line=row(card,title,"",value+unit,null);
        TextView number=(TextView)line.getChildAt(1);
        android.widget.SeekBar bar=new android.widget.SeekBar(this);
        bar.setContentDescription(title);
        bar.setMin(min); bar.setMax(max); bar.setProgress(value);
        bar.setMinimumHeight(dp(48));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(android.widget.SeekBar b,int n,boolean user) {
                if (!user) return;
                number.setText(n+unit);
                save.accept(n);
                observer.run();
            }
            public void onStartTrackingTouch(android.widget.SeekBar b){}
            public void onStopTrackingTouch(android.widget.SeekBar b){}
        });
        card.addView(bar);
    }
    private void overlay() {
        try {
            if (!android.provider.Settings.canDrawOverlays(this)) {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:"+getPackageName())));
                toast("请允许悬浮窗权限，返回后再点框选");
                return;
            }
            startService(new Intent(this,OverlayPicker.class));
            toast("切换到目标应用后点悬浮球");
            moveTaskToBack(true);
        } catch (RuntimeException e) {toast("无法打开悬浮窗，请检查系统权限");}
    }

    private LinearLayout box(int color) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(20));
        
        l.setBackground(g);
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        return l;
    }

    private LinearLayout.LayoutParams block() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        return lp;
    }

    private TextView sectionLabel(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(MUTED);
        v.setTextSize(14);
        v.setPadding(dp(4), dp(14), 0, dp(2));
        return v;
    }

    private void openArea(boolean rear,boolean fullScreen) {
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar);
        boolean land=Prefs.landscape(this);
        int w=rear?RearTouchArea.width():land?2608:1200;
        int h=rear?RearTouchArea.height():land?1200:2608;
        String key=rear?REAR_EDITOR_RATIO:Prefs.targetRatioKey(this);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackgroundColor(BACKGROUND);
        applyInsets(sheet, sheet, 16, 12, 12);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        sheet.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, 0, 0, dp(12));
        scroll.addView(body);
        body.addView(label(rear?"背屏触控区":"主屏目标区",28,INK,true));
        body.addView(label((rear?"共用触控区":engine.name()+(land?" · 横屏":" · 竖屏"))+"  ·  "+w+" × "+h+" px",14,MUTED,false),block());
        RectPickerView picker=new RectPickerView(this);
        picker.setSnap(false);
        picker.setContentDescription(rear?"背屏可触区域":"主屏映射区域");
        if (rear) {
            Prefs.RearInput saved=Prefs.loadRearInput(this);
            picker.setCamRight(saved.cameraRight);
            float[] r=RearTouchArea.toPreview(saved.edges);
            picker.l=r[0];picker.t=r[1];picker.r=r[2];picker.b=r[3];
        } else {
            picker.setKind(RectPickerView.KIND_MAIN);
            picker.setMainLandscape(land);
            float[] r=Prefs.loadDstPx(this);
            if (fullScreen) picker.setRectPct(50,50,100,100);
            else if (r==null) picker.setRectPct(50,50,50,50);
            else {picker.l=r[0]/w;picker.t=r[1]/h;picker.r=r[2]/w;picker.b=r[3]/h;}
        }
        picker.restoreAspectMode(sp.getFloat(key,0));
        LinearLayout preview=box(SURFACE);
        TextView dimensions=label("",14,ACCENT,true);
        preview.addView(dimensions);
        LinearLayout.LayoutParams layout=block();
        layout.gravity=Gravity.CENTER_HORIZONTAL;
        preview.addView(picker,layout);
        preview.addView(label("拖动框内移动，拖动四角缩放。"+(rear && RearTouchArea.cameraRatio()>0?"镜头区不可选。":""),13,MUTED,false),block());
        body.addView(preview,block());
        String[] names = {"自由", "1:1", "4:3", "16:9", "3:4", rear?"全触控区":"全屏"};
        float[] ratios = {0f, 1f, 4f / 3f, 16f / 9f, 3f / 4f, -1f};
        Button[] presets = new Button[names.length];
        body.addView(sectionLabel("选框比例"));
        for (int start = 0; start < names.length; start += 3) {
            LinearLayout row = new LinearLayout(this);
            for (int i = start; i < start + 3; i++) {
                final float ratio = ratios[i];
                presets[i] = action(names[i], v -> {
                    picker.setAspectPreset(Math.max(0f, ratio));
                    if (ratio < 0f) picker.setRectPct(50f, 50f, 100f, 100f);
                });
                row.addView(presets[i], splitWeight(i > start));
            }
            body.addView(row, block());
        }
        Runnable updateSelection = () -> {
            float[] size = picker.getRectPct();
            boolean full = size[2] >= 99.99f && size[3] >= 99.99f;
            for (int i = 0; i < presets.length; i++) {
                boolean selected = ratios[i] == picker.getFixedRatio() && (!full || ratios[i] > 0f)
                        || full && ratios[i] < 0f;
                presets[i].setSelected(selected);
                presets[i].setTextColor(selected ? 0xffffffff : INK);
            }
            dimensions.setText("已选  "+Math.round((picker.r-picker.l)*w)+" × "+Math.round((picker.b-picker.t)*h)+" px"
                    +"   ·   "+fmt(size[2])+"% × "+fmt(size[3])+"%");
        };
        picker.setOnRegionChanged(updateSelection);

        LinearLayout tools = new LinearLayout(this);
        if (rear) {
            Button measure=action("背屏划选",null);
            configureRearProbe(dialog,picker,measure);
            tools.addView(measure,splitWeight(false));
        }
        tools.addView(action("输入百分比",v -> numberDialog(picker)),splitWeight(rear));
        body.addView(tools,block());
        if (rear && RearTouchArea.cameraRatio()>0) {
        MappingControls.MappingSwitch camera = new MappingControls.MappingSwitch(this);
        camera.setContentDescription("镜头示意放在右侧");
        camera.setChecked(picker.isCamRight());
        camera.setOnCheckedChangeListener((button, right) -> picker.setCamRight(right));
        LinearLayout position=row(group(body,null),"镜头示意放在右侧","仅调整预览方向","",null);
        position.addView(camera,new LinearLayout.LayoutParams(dp(64),dp(48)));
        }
        LinearLayout footer = new LinearLayout(this);
        footer.setBackground(panel(SURFACE,SURFACE,22));
        footer.setPadding(dp(8), dp(8), dp(8), dp(8));
        footer.addView(action("取消", v -> dialog.dismiss()), splitWeight(false));
        Button save = action("保存选框", v -> {
            if (!rear) {
                float[] rect={Math.round(picker.l*w),Math.round(picker.t*h),Math.round(picker.r*w),Math.round(picker.b*h)};
                if (rect[2]-rect[0]<20 || rect[3]-rect[1]<20) {toast("宽高至少 20 px");return;}
                Prefs.saveDstPx(this,rect[0],rect[1],rect[2],rect[3]);
                Profiles.updateActiveRect(this,rect);
            } else {
            try {
                Prefs.saveRearInputRegion(this,
                        RearTouchArea.toRaw(new float[]{picker.l, picker.t, picker.r, picker.b}),
                        picker.isCamRight());
            } catch (IllegalArgumentException error) {
                toast("请选择有效的背屏区域");
                return;
            } catch (java.io.IOException error) {
                toast("背屏选框保存失败");
                return;
            }
            }
            sp.edit().putFloat(key,picker.getFixedRatio()).apply();
            dialog.dismiss();
            if (page==Page.HOME) showHome(); else openFolder();
            toast(rear?"共用背屏触控区已保存":"主屏目标区已保存");
        });
        save.setTag("primary");
        footer.addView(save, splitWeight(true));
        sheet.addView(footer, block());

        styleControls(sheet);
        updateSelection.run();
        dialog.setContentView(sheet);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(-1, -1);
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarColor(BACKGROUND);
            window.setNavigationBarColor(BACKGROUND);
            window.getDecorView().setSystemUiVisibility(0x2010);
        }
        sheet.requestApplyInsets();
    }

    private File rearProbeFile() {
        return new File(getFilesDir(), "rear-probe.flag");
    }

    private void configureRearProbe(Dialog dialog, RectPickerView preview, Button button) {
        File flag = rearProbeFile();
        final String[] current = {null};
        Runnable stop = () -> {
            current[0] = null;
            flag.delete();
            button.setText("从背屏划选");
        };
        dialog.setOnDismissListener(d -> {
            ui.removeCallbacks(stop);
            if (current[0] != null) stop.run();
        });
        button.setOnClickListener(view -> {
            if (current[0] == null) {
                if (!MappingEngine.running || MappingEngine.busy) {
                    toast("请先在首页启动映射，再返回这里划选");
                    return;
                }
                String token = java.util.UUID.randomUUID().toString();
                try {
                    java.nio.file.Files.write(flag.toPath(), token.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                } catch (java.io.IOException error) {
                    toast("无法开启背屏采样");
                    return;
                }
                current[0] = token;
                button.setText("读取刚划的范围");
                ui.postDelayed(stop, 23000);
                toast("背屏触摸暂不映射。23 秒内沿想用的区域划一圈，抬手后点读取");
                return;
            }
            String token = current[0];
            File log = new File(getFilesDir(), "backpad.log");
            commands.execute(() -> {
                float[] region = readRearProbe(log, token);
                ui.post(() -> {
                    if (!dialog.isShowing() || !token.equals(current[0])) return;
                    if (region == null) {
                        toast("还没有足够的触点，请在背屏划过四边并抬手");
                        return;
                    }
                    ui.removeCallbacks(stop);
                    stop.run();
                    float[] edges = RearTouchArea.toPreview(region);
                    preview.l = edges[0];
                    preview.t = edges[1];
                    preview.r = edges[2];
                    preview.b = edges[3];
                    preview.setAspectPreset(0f);
                    toast("已读取划选，保存后应用");
                });
            });
        });
    }

    private static float[] readRearProbe(File log, String token) {
        String prefix = "[rear-probe] " + token + " ";
        float[] region = null;
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long length = input.length();
            input.seek(Math.max(0, length - 65536));
            if (length > 65536) input.readLine();
            String line;
            while ((line = input.readLine()) != null) {
                if (line.startsWith(prefix)) {
                    float[] parsed = parseRearRange(line.substring(prefix.length()));
                    if (parsed != null) region = parsed;
                }
            }
        } catch (java.io.IOException ignored) { }
        return region;
    }

    private static float[] parseRearRange(String values) {
        String[] fields = values.split(",");
        if (fields.length != 4) return null;
        try {
            int l = Integer.parseInt(fields[0]);
            int t = Integer.parseInt(fields[1]);
            int r = Integer.parseInt(fields[2]);
            int b = Integer.parseInt(fields[3]);
            if (l < 0 || t < 0 || r >= 97600 || b >= 59600
                    || r - l < 9760 || b - t < 5960) return null;
            return new float[]{l / 97600f, t / 59600f, r / 97600f, b / 59600f};
        } catch (NumberFormatException error) {
            return null;
        }
    }

    private void numberDialog(RectPickerView target) {
        LinearLayout form=box(SURFACE);
        String[] labels={"中心 X (%)","中心 Y (%)","宽度 (%)","高度 (%)"};
        float[] values=target.getRectPct();
        android.widget.EditText[] fields=new android.widget.EditText[4];
        for (int i=0;i<4;i++) {
            LinearLayout line=new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(label(labels[i],15,INK,false),weight());
            fields[i]=numEdit(labels[i]);
            fields[i].setText(fmt(values[i]));
            fields[i].setContentDescription(labels[i]);
            fields[i].setMinHeight(dp(48));
            fields[i].setSelectAllOnFocus(true);
            line.addView(fields[i],weight());
            form.addView(line);
        }
        ScrollView scroll=new ScrollView(this);
        scroll.addView(form);
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this,dev.hyperback.gestures.R.style.MappingDialog).setTitle("按百分比调整")
                .setView(scroll).setNegativeButton("取消",null).setPositiveButton("应用",null).create();
        dialog.setOnShowListener(d -> dialog.getButton(-1).setOnClickListener(v -> {
            for (int i=0;i<4;i++) {
                try {
                    values[i]=Float.parseFloat(fields[i].getText().toString());
                    if (!Float.isFinite(values[i]) || values[i]<(i<2?0:2) || values[i]>100)
                        throw new NumberFormatException();
                } catch (NumberFormatException ex) {
                    fields[i].setError(i<2?"请输入 0 至 100":"请输入 2 至 100");
                    fields[i].requestFocus();
                    return;
                }
            }
            target.setAspectPreset(0f);
            target.setRectPct(values[0],values[1],values[2],values[3]);
            dialog.dismiss();
        }));
        dialog.show();
    }

    private android.widget.EditText textEdit(String hint) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        e.setTextColor(INK);
        e.setHintTextColor(MUTED);
        return e;
    }

    private android.widget.EditText numEdit(String hint) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setHint(hint);
        e.setTextSize(16);
        e.setHintTextColor(MUTED);
        e.setTextColor(INK);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setPadding(dp(4), dp(2), dp(4), dp(2));
        return e;
    }

    private static String fmt(float v) {
        return String.format(java.util.Locale.US, "%.1f", v);
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private void clearProfileSettings(String id) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        SharedPreferences.Editor edit = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith("profile_" + id + "_") || key.equals("orientation_"+id) || key.startsWith("stick_sens_"+id+"_") || key.startsWith("sens_" + id + "_"))
                edit.remove(key);
        }
        edit.apply();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private Button action(String text, View.OnClickListener click) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(click);
        return button;
    }

    private LinearLayout.LayoutParams splitWeight(boolean inset) {
        LinearLayout.LayoutParams params = weight();
        if (inset) params.setMarginStart(dp(8));
        return params;
    }

    private void applyInsets(View surface, View body, int side, int top, int bottom) {
        body.setPadding(dp(side),dp(top),dp(side),dp(bottom));
        surface.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            body.setPadding(dp(side) + bars.left, dp(top) + bars.top,
                    dp(side) + bars.right, dp(bottom) + bars.bottom);
            return insets;
        });
    }

    private android.graphics.drawable.GradientDrawable panel(int fill, int stroke, int radius) {
        android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
        surface.setColor(fill);
        surface.setCornerRadius(dp(radius));
        surface.setStroke(dp(1), stroke);
        return surface;
    }

    private String rearRegionSummary() {
        float[] r=RearTouchArea.toPreview(Prefs.loadRearInput(this).edges);
        return Math.round((r[2]-r[0])*RearTouchArea.width())+" × "+Math.round((r[3]-r[1])*RearTouchArea.height())+" px";
    }
    private LinearLayout pageContent(Page target, String title, String description) {
        page = target;
        applyRow=null;
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(4),dp(20),dp(26));
        android.widget.ImageView back=new android.widget.ImageView(this);
        back.setImageResource(dev.hyperback.gestures.R.drawable.pad_back);
        back.setScaleType(android.widget.ImageView.ScaleType.FIT_START);
        back.setPadding(0,dp(12),dp(24),dp(12));
        back.setContentDescription("返回");

        back.setOnClickListener(v -> onBackPressed());
        body.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        body.addView(label(title, 28, INK, true), block());
        if (!description.isEmpty()) body.addView(label(description, 14, MUTED, false), block());
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BACKGROUND);
        scroll.setFillViewport(true);
        scroll.addView(body);
        applyInsets(scroll, body, 20, 4, 26);
        setContentView(scroll);
        return body;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        if (bold) label.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        return label;
    }

    private void checkHook(TextView result) {
        if (android.os.Build.VERSION.SDK_INT < 33) {
            result.setText("背屏 Hook 需要 Android 13 或更新版本");
            return;
        }
        result.setText("正在检查背屏 Hook…");
        Runnable timeout = () -> result.setText("Hook 未响应。请检查 LSPosed 总开关及「背屏」作用域");
        ui.postDelayed(timeout, 3500);
        android.os.ResultReceiver receiver = new android.os.ResultReceiver(ui) {
            @Override protected void onReceiveResult(int code, Bundle data) {
                ui.removeCallbacks(timeout);
                result.setText(data.getString("message"));
            }
        };
        try {
            sendBroadcast(new Intent(BackPadHook.CHECK).setPackage(BackPadHook.TARGET)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra("reply", receiver));
        } catch (RuntimeException error) {
            ui.removeCallbacks(timeout);
            result.setText("检查请求发送失败");
        }
    }

    private void showDiagnostics() {
        LinearLayout body = pageContent(Page.DIAGNOSTICS, "连接与诊断", "检查 Root 授权和背屏服务。");
        TextView result = label("等待检查", 16, INK, false);
        LinearLayout checks=group(body,"检查结果");
        result.setPadding(dp(16),dp(12),dp(16),dp(12));
        checks.addView(result);
        LinearLayout actions=group(body,"诊断工具");
        row(actions,"检查 Root 权限","","›", () -> {
            result.setText("正在检查 Root…");
            commands.execute(() -> {
                boolean allowed = engine.runRoot("test \"$(id -u)\" = 0", 8);
                ui.post(() -> result.setText(allowed ? "Root 权限已授权" : "Root 未授权或响应超时"));
            });
        });
        row(actions,"停止映射并恢复背屏","","›", () -> engine.execute(false,ok -> result.setText(ok?"映射已停止，背屏已恢复":MappingEngine.error)));
        row(actions,"检查背屏 Hook","","›", () -> checkHook(result));
        row(actions,"复测背屏框外触摸","","›", () -> startRearAudit());
        row(actions,"查看启动日志","","›", () -> {
            File log = new File(getFilesDir(), "backpad.log");
            try {
                byte[] bytes = java.nio.file.Files.readAllBytes(log.toPath());
                int start = Math.max(0, bytes.length - 3200);
                String tail = new String(bytes, start, bytes.length - start, java.nio.charset.StandardCharsets.UTF_8);
                new android.app.AlertDialog.Builder(this,dev.hyperback.gestures.R.style.MappingDialog).setTitle("映射日志").setMessage(tail)
                    .setPositiveButton("关闭", null).show();
            } catch (java.io.IOException error) {
                result.setText("暂无启动日志");
            }
        });
        row(actions,"方向校准","","›", () -> {
            if (MappingEngine.busy || engine.pending()) toast("请先停止映射再校准");
            else startActivity(new Intent(this, CalibActivity.class));
        });
        
    }

    private void startRearAudit() {
        if (MappingEngine.busy || !MappingEngine.running) {
            toast("请先在首页启动映射");
            return;
        }
        File flag = rearProbeFile();
        String token = "a-" + java.util.UUID.randomUUID();
        try {
            java.nio.file.Files.write(flag.toPath(),
                    token.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        } catch (java.io.IOException error) {
            toast("无法开启背屏复测");
            return;
        }
        new android.app.AlertDialog.Builder(this,dev.hyperback.gestures.R.style.MappingDialog)
                .setTitle("复测背屏框外触摸")
                .setMessage("20 秒内，在背屏框内点一下并抬手，再在你发现有问题的框外位置点一下并抬手。每次都从空中落指。完成后点查看结果。")
                .setPositiveButton("查看结果", (dialog, which) -> showRearAudit(token))
                .setNegativeButton("取消", null)
                .setOnDismissListener(dialog -> flag.delete())
                .show();
    }

    private void showRearAudit(String token) {
        File log = new File(getFilesDir(), "backpad.log");
        String prefix = "[rear-audit] " + token + " ";
        StringBuilder report = new StringBuilder();
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long offset = Math.max(0, input.length() - 16384);
            input.seek(offset);
            if (offset > 0) input.readLine();
            String line;
            int count = 0;
            while ((line = input.readLine()) != null) {
                if (!line.startsWith(prefix)) continue;
                String[] fields = line.substring(prefix.length()).split(" ");
                if (fields.length == 2 && "crop".equals(fields[0])) {
                    report.append("运行中的框（左、上、右、下）\n").append(fields[1]).append('\n');
                } else if (fields.length == 4) {
                    report.append(++count).append(". 触点 ").append(fields[1])
                            .append("  ").append("1".equals(fields[2]) ? "框内" : "框外")
                            .append("  ").append("1".equals(fields[3]) ? "有映射按压" : "无映射按压")
                            .append('\n');
                }
            }
        } catch (java.io.IOException ignored) { }
        if (report.length() == 0) {
            report.append("未收到背屏原始触点。请在首页停止并重新启动映射后，再复测一次。");
        }
        String result = report.toString();
        new android.app.AlertDialog.Builder(this,dev.hyperback.gestures.R.style.MappingDialog)
                .setTitle("背屏复测结果")
                .setMessage(result)
                .setPositiveButton("复制结果", (dialog, which) -> {
                    android.content.ClipboardManager clipboard = getSystemService(android.content.ClipboardManager.class);
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("背屏复测结果", result));
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void editStick() {
        Stick current = Stick.load(this);
        boolean land = Prefs.landscape(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        String[] names = {"圆心 X", "圆心 Y", "最大半径", "中心死区（背屏）"};
        int[] values = {current.x, current.y, current.radius, current.dead};
        android.widget.EditText[] fields = new android.widget.EditText[4];
        for (int i=0; i<4; i++) {
            LinearLayout line = new LinearLayout(this);
            line.addView(label(names[i], 15, INK, false), weight());
            fields[i] = numEdit(names[i]);
            fields[i].setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            fields[i].setContentDescription(names[i]);
            fields[i].setTextSize(18);
            fields[i].setMinHeight(dp(48));
            fields[i].setText(String.valueOf(values[i]));
            line.addView(fields[i], weight());
            form.addView(line);
        }
        form.addView(label("半径至少 12 px，圆周须在主屏内。死区为 0 至 48 px。", 13, MUTED, false));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this,dev.hyperback.gestures.R.style.MappingDialog)
                .setTitle(land ? "摇杆 · 2608 × 1200" : "摇杆 · 1200 × 2608")
                .setView(scroll).setNegativeButton("取消", null).setPositiveButton("保存", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(-1).setOnClickListener(v -> {
            try {
                for (int i=0; i<4; i++) values[i] = Integer.parseInt(fields[i].getText().toString());
                new Stick(values[0], values[1], values[2], values[3]).save(this);
                openFolder();
                dialog.dismiss();
            } catch (IllegalArgumentException bad) { toast("请检查圆心、半径和死区范围"); }
        }));
        dialog.show();
    }

    private void editTarget() {
        if (Stick.enabled(this)) { editStick(); return; }
        float[] current = Prefs.loadDstPx(this);
        if (current == null) current = new float[]{0, 0, 400, 400};
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(8), dp(24), 0);
        String[] labels = {"左边 X", "上边 Y", "右边 X", "下边 Y"};
        android.widget.EditText[] fields = new android.widget.EditText[4];
        for (int i = 0; i < 4; i++) {
            TextView label = new TextView(this);
            label.setText(labels[i] + (Prefs.landscape(this) ? " · 横屏像素" : " · 竖屏像素"));
            form.addView(label);
            fields[i] = numEdit(labels[i]);
            fields[i].setText(String.valueOf((int) current[i]));
            fields[i].setTextSize(18);
            form.addView(fields[i]);
        }
        ScrollView scroll=new ScrollView(this);
        scroll.addView(form);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this,dev.hyperback.gestures.R.style.MappingDialog)
            .setTitle(Prefs.landscape(this) ? "横屏目标 · 2608 × 1200" : "竖屏目标 · 1200 × 2608")
            .setView(scroll).setNegativeButton("取消", null).setPositiveButton("保存", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(-1).setOnClickListener(v -> {
            try {
                float[] r = new float[4];
                for (int i = 0; i < 4; i++) r[i] = Float.parseFloat(fields[i].getText().toString());
                if (!(r[0] >= 0 && r[1] >= 0 && r[2] <= (Prefs.landscape(this) ? 2608 : 1200) && r[3] <= (Prefs.landscape(this) ? 1200 : 2608)
                        && r[2]-r[0]>=20 && r[3]-r[1]>=20)) throw new IllegalArgumentException();
                Prefs.saveDstPx(this, r[0], r[1], r[2], r[3]);
                Profiles.updateActiveRect(this, r);
                openFolder();
                dialog.dismiss();
            } catch (IllegalArgumentException error) { toast("宽高至少 20 px，且不能超出屏幕"); }
        }));
        dialog.show();
    }

    private void styleControls(View view) {
        if (view instanceof Button && !(view instanceof Switch)) {
            Button button = (Button) view;
            boolean primary = "primary".equals(button.getTag());
            button.setTextColor(primary ? 0xffffffff : INK);
            button.setTextSize(14);
            button.setMinHeight(dp(48));
            button.setMinWidth(0);
            button.setPadding(dp(8), dp(5), dp(8), dp(5));
            button.setBackgroundTintList(null);
            button.setStateListAnimator(null);
            button.setElevation(0);
            android.graphics.drawable.StateListDrawable shapes = new android.graphics.drawable.StateListDrawable();
            shapes.addState(new int[]{android.R.attr.state_selected}, panel(ACCENT, 0xff1765da, 16));
            shapes.addState(new int[0], panel(primary ? ACCENT : SURFACE,
                    primary ? 0xff1765da : 0xffe6e7eb, 16));
            android.graphics.drawable.RippleDrawable background =
                    new android.graphics.drawable.RippleDrawable(
                            android.content.res.ColorStateList.valueOf(primary ? 0x33203642 : 0x33d0eaff),
                            shapes, null);
            button.setBackground(background);
            background.setState(button.getDrawableState());
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) styleControls(group.getChildAt(i));
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
