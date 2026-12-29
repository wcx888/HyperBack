package dev.hyperback.gestures;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import com.leaf.hyperdragshare.codex.StockSettingsNavigation;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.*;

public final class SettingsActivity extends ComponentActivity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        WindowManager.LayoutParams windowLayout = getWindow().getAttributes();
        windowLayout.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        getWindow().setAttributes(windowLayout);
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setStatusBarContrastEnforced(false);
        getWindow().setNavigationBarContrastEnforced(false);
        if (state != null) {
            page = Math.max(0,Math.min(titles.length-1,state.getInt("page")));
            if (titles[page].isEmpty()) page = SETTINGS;
            int[] savedOffsets = state.getIntArray("pageOffsets");
            if (savedOffsets != null && savedOffsets.length == pageOffsets.length) {
                System.arraycopy(savedOffsets,0,pageOffsets,0,pageOffsets.length);
            }
            initialScroll = state.getInt("scroll");
            searchText = state.getString("query","");
            directoryOrigin = state.getInt("origin",-1);
            directoryTarget = state.getInt("target",-1);
        }
        navigationHost = new FrameLayout(this);
        navigationHost.setBackground(new GlassSurface(navigationHost,0,true));
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xfff6f6f8));
        stockNavigation = new StockSettingsNavigation(this,() -> open(parentPage(page),true));
        navigationHost.addView(stockNavigation.getView(),new FrameLayout.LayoutParams(-1,-1));
        navigationHost.setOnApplyWindowInsetsListener((view,insets) -> {
            settingsInsets = insets;
            if (settingsFrame != null) settingsFrame.dispatchApplyWindowInsets(insets);
            return insets;
        });
        setContentView(navigationHost);
        backNavigation = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { if(page==0 && homeSearch!=null){homeSearch.setText("");homeSearch.clearFocus();return;} open(parentPage(page),true); }
        };
        getOnBackPressedDispatcher().addCallback(this,backNavigation);
        render();
        int appearance = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        getWindow().getInsetsController().setSystemBarsAppearance(appearance,appearance);
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("page",page);
        state.putString("query",searchText);
        state.putInt("origin",directoryOrigin);
        state.putInt("target",directoryTarget);
        state.putIntArray("pageOffsets",pageOffsets);
        state.putInt("scroll",currentScroll == null ? 0 : currentScroll.getScrollY());
        super.onSaveInstanceState(state);
    }
    private int initialScroll;
    private ScrollView currentScroll;
    private int page;
    private int logTab;
    private FrameLayout settingsFrame;
    private FrameLayout navigationHost;
    private OnBackPressedCallback backNavigation;
    private int navigationDirection;
    private StockSettingsNavigation stockNavigation;
    private WindowInsets settingsInsets;
    private View homeHeader;
    private CatalogGlass.Tabs tabs;
    private final int[] backdropLocation = new int[2];
    private final java.util.ArrayList<Runnable> refreshAdvancedControls = new java.util.ArrayList<>();
    private static final int SETTINGS = 6, ABOUT = 7, SCOPES = 8, SAFE = 9, LOGS = 10, VIEW_LOG = 11;
    private static final int EXPORT_DIRECTORY = 814;
    private static final int REAR_CHARGE = 12;
    private static final int GAME_FOLLOW_UP = 13;
    private static final int CROSS_APP_FREEFORM = 14;
    private static final int SIDEBAR = 15;
    private static final int REAR_SCREEN = 16;
    private static final int REAR_DISPLAY = 17;
    private static final int THUMB_PALETTE = 18;
    private static final int THUMB_TRIGGER = 19, THUMB_RANGES = 20, THUMB_ACTIONS = 21, THUMB_HONEYCOMB = 22;
    private static final int ORIGINAL_GESTURES = 23;
    private static final int DUAL_MOBILE_SIGNAL = 24, CAPTURE=25, SPEED=26, DOCK=27, RECENTS=28, FIND=29, ACTIVE=30;
    private int demoLevel=75;
    private void showChargeDemo(boolean rear,int style){
        android.app.Dialog dialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        android.widget.FrameLayout box=new android.widget.FrameLayout(this);
        box.setBackgroundColor(android.graphics.Color.BLACK);
        int center=android.view.Gravity.CENTER;
        if(rear){
            RearCharge v=(RearCharge)RearCharge.preview(this,style,demoLevel);
            box.addView(v,new android.widget.FrameLayout.LayoutParams(-1,-2,center));
        }else{
            WaveView v=new WaveView(this,e->{},style==2);
            v.setProgress(demoLevel);
            box.addView(v,new android.widget.FrameLayout.LayoutParams(-1,-1));
            android.widget.TextView label=new android.widget.TextView(this);
            label.setText(demoLevel+"%");label.setTextSize(56);label.setGravity(center);
            if(style==2){
                label.setText(ChargeReadout.demo().label(demoLevel));
            }
            label.setTextColor(-1);label.setShadowLayer(9,0,3,0xaa000000);
            box.addView(label,new android.widget.FrameLayout.LayoutParams(-2,-2,center));
            v.post(()->{if(v.isAttachedToWindow())v.startAnim();});
        }
        box.setOnClickListener(v->dialog.dismiss());
        dialog.setContentView(box);
        dialog.show();
        dialog.getWindow().setLayout(-1,-1);
        dialog.getWindow().getInsetsController().hide(android.view.WindowInsets.Type.systemBars());
    }
    private Toast changeToast;
    private String searchText="";
    private final java.util.concurrent.ExecutorService operations = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final String[] titles = {"HyperBack","mBack 手势","单手模式","小白条","正面充电动画","装睡模式","设置","关于","重启作用域","安全模式","日志","查看日志","背屏充电动画","超级游戏模式","小窗管理","侧边条","超级背屏 Pro","背屏显示进化","拇指快捷盘","底角触发","手势生效范围","快捷动作","二段蜂巢","手势增强","双排信号","截屏","网速指示器","桌面底栏","最近任务","搜索功能","已开启功能","手势与交互","窗口与游戏","充电与电池","系统桌面","系统界面","系统框架","应用后台保护"};
    private static final int INPUTS=31, WINDOWS=32, ENERGY=33, LAUNCHER=34, UI_GROUP=35, FRAMEWORK=36, KEEP=37;

    private final int[] pageOffsets = new int[titles.length];

    private int directoryOrigin=-1,directoryTarget=-1;
    private int parentPage(int route) {
        if (route==directoryTarget && directoryOrigin>=0) return directoryOrigin;
        if(route==1||route==2||route==3||route==5||route==THUMB_PALETTE||route==ORIGINAL_GESTURES)return INPUTS;
        if(route==GAME_FOLLOW_UP||route==CROSS_APP_FREEFORM||route==SIDEBAR)return WINDOWS;
        if(route==4||route==REAR_CHARGE)return ENERGY;
        if(route==DOCK||route==RECENTS)return LAUNCHER;
        if(route==SPEED||route==DUAL_MOBILE_SIGNAL)return UI_GROUP;
        if(route==CAPTURE||route==KEEP)return FRAMEWORK;
        if (route == VIEW_LOG) return LOGS;
        if (route == REAR_DISPLAY) return REAR_SCREEN;
        if (route == THUMB_RANGES && android.os.Build.VERSION.SDK_INT >= 33) return INPUTS;
        if (route >= THUMB_TRIGGER && route <= THUMB_HONEYCOMB) return THUMB_PALETTE;
        if (route >= SCOPES && route <= LOGS) return SETTINGS;
        return 0;
    }

    private void open(int target) { open(target,false); }

    private void open(int target,boolean back) {
        if (target == page) return;
        if(page==0 && !searchText.isEmpty() && tabIndex(target)<0){
            directoryOrigin=0;directoryTarget=target;
        }
        if(page==0 && getCurrentFocus() instanceof EditText input){
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
            input.clearFocus();
        }
        if ((page==FIND || page==ACTIVE) && !back) { directoryOrigin=page;directoryTarget=target; }
        if (target==0 || target==FIND || target==ACTIVE) {directoryTarget=directoryOrigin=-1;}
        if (currentScroll != null) pageOffsets[page] = currentScroll.getScrollY();
        navigationDirection = tabIndex(page) >= 0 && tabIndex(target) >= 0 ? 0 : back ? -1 : 1;
        page = target;
        Diagnostics.record(this,"打开 "+titles[target]);
        initialScroll = pageOffsets[target];
        currentScroll = null;
        render();
    }

    private void mountPage(FrameLayout frame) {
        stockNavigation.show(frame,navigationDirection);
        navigationDirection = 0;
        if (settingsInsets != null) frame.dispatchApplyWindowInsets(settingsInsets);
    }

    private void link(LinearLayout parent,int target,String description) {
        detailRow(parent,titles[target],description,() -> open(target));
    }

    private void detailRow(LinearLayout parent,String title,String description,Runnable clicked) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16),dp(8),dp(15),dp(8));
        row.setMinimumHeight(dp(62));
        row.setBackground(rowFeedback());
        row.setFocusable(true);
        row.setOnTouchListener((v,e) -> {
            if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return false;
            int a=e.getActionMasked();
            boolean press=a==android.view.MotionEvent.ACTION_DOWN;
            if (press || a==android.view.MotionEvent.ACTION_CANCEL || a==android.view.MotionEvent.ACTION_UP)
                v.animate().scaleX(press?.973f:1f).scaleY(press?.965f:1f)
                    .setDuration(press?76:280).setInterpolator(press?new android.view.animation.DecelerateInterpolator():
                        new android.view.animation.OvershootInterpolator(1.55f)).start();
            return false;
        });
        row.setOnClickListener(v -> clicked.run());
        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        label(copy,title,16).setPadding(0,0,0,0);
        if (!description.isEmpty()) label(copy,description,14).setPadding(0,dp(2),0,0);
        Glyph arrow = new Glyph(this,Glyph.NEXT,0xffa2a2aa);
        row.addView(arrow,new LinearLayout.LayoutParams(dp(18),dp(18)));
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
    }

    private android.graphics.drawable.GradientDrawable rounded(int color,int radius) {
        var shape = new android.graphics.drawable.GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private android.graphics.drawable.Drawable rowFeedback() {
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x22376eac),null,rounded(-1,18));
    }

    private View action(String text) { return CatalogGlass.button(this,text,true); }

    private Button rowAction(String text) {
        Button button = new Button(this,null,android.R.attr.borderlessButtonStyle);
        button.setAllCaps(false);
        button.setText(text);
        button.setTextColor(0xff19191c);
        button.setTextSize(16);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setBackground(rowFeedback());
        button.setMinimumHeight(dp(49));
        button.setMinHeight(dp(49));
        button.setPadding(dp(16),dp(6),dp(16),dp(6));
        return button;
    }

    private ImageView logo(int radius) {
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.hb_icon);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view,android.graphics.Outline outline) {
                outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(radius));
            }
        });
        logo.setClipToOutline(true);
        logo.setContentDescription("HyperBack 图标");
        return logo;
    }

    private void addPrimary(LinearLayout parent,View button) {
        var params = new LinearLayout.LayoutParams(-2,-2);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        params.topMargin = dp(14);
        parent.addView(button,params);
        parent.setClipChildren(false);
    }

    private void marginBottom(LinearLayout parent,android.view.View view,int margin) {
        var params = new LinearLayout.LayoutParams(-1,-2);
        params.bottomMargin = dp(margin);
        parent.addView(view,params);
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private LinearLayout section(LinearLayout parent, String title) {
        if (title != null) {
            TextView heading=label(parent,title,16);
            heading.setTextSize(14);
            heading.setTextColor(0xff717179);
            heading.setPadding(dp(12),dp(20),dp(12),dp(8));
            heading.setAccessibilityHeading(true);
        }
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(4),dp(4),dp(4),dp(4));
        card.setBackground(new GlassSurface(card,dp(21),false));
        var layout = new LinearLayout.LayoutParams(-1,-2);
        if (title == null && parent.getChildCount()>0 &&
                parent.getChildAt(parent.getChildCount()-1).getBackground() instanceof GlassSurface)
            layout.topMargin=dp(14);
        parent.addView(card,layout);
        return card;
    }

    private void render() {
        refreshAdvancedControls.clear();
        homeSearch=null;
        if (page == ORIGINAL_GESTURES) {
            settingsFrame = new FrameLayout(this);
            settingsFrame.addView(StockSettingsNavigation.gesturePage(this,new GestureGlassControls(this),
                    () -> open(parentPage(ORIGINAL_GESTURES),true)),new FrameLayout.LayoutParams(-1,-1));
            homeHeader = null;
            tabs = null;
            currentScroll = null;
            mountPage(settingsFrame);
            backNavigation.setEnabled(false);
            return;
        }
        SharedPreferences prefs = Config.preferences(this);
        int previousY = currentScroll == null ? initialScroll : currentScroll.getScrollY();
        ScrollView scroll = currentScroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.post(() -> scroll.scrollTo(0, previousY));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        content.setPadding(pad, pad, pad, pad);
        scroll.addView(content);
        boolean topLevel = tabIndex(page) >= 0;
        boolean reuseTabs = topLevel && tabs != null && tabs.getParent() == settingsFrame;
        if (!reuseTabs) {
            settingsFrame = new FrameLayout(this);
            settingsFrame.setBackground(new GlassSurface(settingsFrame,0,true));
            tabs = topLevel ? CatalogGlass.tabs(this,tabIndex(page),this::selectTab) : null;
        }

        FrameLayout frame = settingsFrame;
        if (homeHeader != null && homeHeader.getParent() == frame) frame.removeView(homeHeader);
        homeHeader = null;
        if (reuseTabs) frame.removeViewAt(0);
        FrameLayout.LayoutParams viewport = new FrameLayout.LayoutParams(-1,-1);
        frame.addView(scroll,0,viewport);
        FrameLayout header = page == 0 ? createHomeHeader(scroll) : null;
        if (header != null) {
            homeHeader = header;
            content.setPadding(pad,dp(64),pad,pad);
            frame.addView(header,new FrameLayout.LayoutParams(-1,dp(76),Gravity.TOP));
        }
        CatalogGlass.Tabs bar = tabs;
        if (bar != null) {
            // Let cards scroll beneath the capsule. Reserve clearance at the end of content.
            content.setPadding(pad,header == null ? pad : dp(64),pad,pad+dp(82));
            if (!reuseTabs) {
                frame.addView(bar,new FrameLayout.LayoutParams(-1,dp(92),Gravity.BOTTOM));
            }
            bar.select(tabIndex(page));
            scroll.setOnScrollChangeListener((view,x,y,oldX,oldY) -> {
                if (y != oldY) {
                    if (header != null) header.getChildAt(0).invalidate();
                }
            });
        }
        frame.setOnApplyWindowInsetsListener((view,insets) -> {
            var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            // Draw behind the gesture handle. Only physical cutouts and actual nav buttons need clearance.
            int controlsBottom = insets.getInsets(WindowInsets.Type.tappableElement()
                    | WindowInsets.Type.displayCutout()).bottom;
            viewport.setMargins(safe.left,safe.top,safe.right,0);
            scroll.setClipToPadding(false);
            scroll.setPadding(0,0,0,controlsBottom);
            scroll.setLayoutParams(viewport);
            if (header != null) {
                FrameLayout.LayoutParams layout = (FrameLayout.LayoutParams)header.getLayoutParams();
                layout.setMargins(safe.left,0,safe.right,0);
                layout.height = safe.top+dp(76);
                header.setLayoutParams(layout);
                View title = header.getChildAt(1);
                FrameLayout.LayoutParams titleLayout = (FrameLayout.LayoutParams)title.getLayoutParams();
                titleLayout.topMargin = safe.top;
                title.setLayoutParams(titleLayout);
            }
            if (bar != null) {
                FrameLayout.LayoutParams layout = (FrameLayout.LayoutParams)bar.getLayoutParams();
                // The lens expands vertically when held. Float it clear of a visible handle
                // without adding an inset to the scrolling viewport.
                int lift = controlsBottom == 0 && insets.isVisible(WindowInsets.Type.navigationBars())
                        ? Math.min(dp(10),safe.bottom) : 0;
                layout.setMargins(safe.left,0,safe.right,controlsBottom+lift);
                bar.setLayoutParams(layout);
            }
            return WindowInsets.CONSUMED;
        });
        if (!reuseTabs) mountPage(frame);
        if (settingsInsets != null) frame.dispatchApplyWindowInsets(settingsInsets);
        frame.requestApplyInsets();
        backNavigation.setEnabled(page != 0 && stockNavigation.getDepth() <= 1);
        if (page != 0) label(content,titles[page],30).setAccessibilityHeading(true);
        if(page==0){homeMenu(content,prefs);return;}
        if(page>=INPUTS){category(content,prefs);return;}
        if(page>=CAPTURE){renderTools(content,prefs);return;}
        if (page == THUMB_PALETTE) {
            LinearLayout categories = section(content,null);
            link(categories,THUMB_TRIGGER,"总开关、左右触发和游戏避让");
            link(categories,THUMB_RANGES,"侧边返回与底部上滑的裁切范围");
            link(categories,THUMB_ACTIONS,"设置快捷动作、名称和菜单预览");
            link(categories,THUMB_HONEYCOMB,"继续斜滑切换到第二层快捷动作");
            return;
        }
        if (page == THUMB_TRIGGER) {
            LinearLayout controls = section(content,"手势");
            option(controls,prefs,ThumbPalette.ENABLED,"启用拇指快捷盘");
            option(controls,prefs,ThumbPalette.LEFT,"左下角触发",true);
            option(controls,prefs,ThumbPalette.RIGHT,"右下角触发",true);
            option(controls,prefs,ThumbPalette.AVOID_GAMES,"游戏中避让",true);
            label(controls,"竖屏解锁时，从底角斜向内上滑，滑到快捷动作上松手。需要启用系统框架作用域。",14);
            return;
        }
        if (page == THUMB_RANGES) {
            LinearLayout ranges = section(content,null);
            option(ranges,prefs,CornerRanges.ENABLED,"裁切系统手势");
            if (prefs.getBoolean(CornerRanges.ENABLED,false)) {
                thumbCut(ranges,prefs,CornerRanges.BACK,"侧边返回裁切高度",
                        "从左右侧边的底端各向上裁掉这段长度。保留上方的返回手势。");
                thumbCut(ranges,prefs,CornerRanges.BOTTOM,"底部上滑裁切宽度",
                        "从底边的左右两端各向内裁掉这段长度。保留中间的回桌面和最近任务手势。");
            }
            label(ranges,"竖屏解锁时生效。首次使用请在 LSPosed 勾选系统框架、系统界面和系统桌面，然后重启手机。",14);
            return;
        }
        if (page == THUMB_HONEYCOMB) {
            LinearLayout honeycomb = section(content,null);
            option(honeycomb,prefs,ThumbPalette.HONEYCOMB,"启用二段蜂巢");
            label(honeycomb,"唤出扇形后继续斜滑，进入蜂巢。往起点收回，返回第一层。",14);
            if (prefs.getBoolean(ThumbPalette.HONEYCOMB,false)) {
                LinearLayout targets = section(content,"蜂巢动作");
                for (int i = 0; i < ThumbPalette.HONEYCOMB_COUNT; i++) {
                    int slot = ThumbPalette.COUNT+i;
                    int choice = ThumbPalette.index(prefs,slot);
                    detailRow(targets,ThumbPalette.name(prefs,slot),
                            "第 "+(i+1)+" 项 · "+shortcutLabel(prefs,ThumbPalette.key(slot),choice),
                            () -> editThumbSlot(prefs,slot));
                }
                detailRow(targets,"预览蜂巢","查看七项快捷动作",() -> previewThumb(prefs,true));
            }
            return;
        }
        if (page == THUMB_ACTIONS) {
            LinearLayout shortcuts = section(content,null);
            for (int slot = 0; slot < ThumbPalette.COUNT; slot++) {
                int position = slot;
                String key = ThumbPalette.key(slot);
                int index = ThumbPalette.index(prefs,slot);
                detailRow(shortcuts,ThumbPalette.name(prefs,slot),"第 "+(slot+1)+" 项 · "+shortcutLabel(prefs,key,index),
                        () -> editThumbSlot(prefs,position));
            }
            detailRow(shortcuts,"预览弹出效果","查看四项快捷动作的玻璃卡片和动画",() -> previewThumb(prefs,false));
            return;
        }
        if (page == REAR_SCREEN) {
            link(section(content,"显示"),REAR_DISPLAY,"超智能显示、翻转亮背屏与生效规则");
            com.backpad.pad.MappingControls.add(this,section(content,"触控"));
            option(section(content,"壁纸操作"),prefs,RearFlip.LOCK_WALLPAPER,"禁用背屏长按换壁纸");
            label(content,"初次设置：在 LSPosed 中勾选「背屏中心」，重启手机。",14);
            return;
        }
        if (page == REAR_CHARGE) {
            LinearLayout charge = section(content,null);
            option(charge,prefs,RearCharge.ENABLED,"启用背屏充电动画");
            LinearLayout chargeOptions = new LinearLayout(this);
            chargeOptions.setOrientation(LinearLayout.VERTICAL);
            charge.addView(chargeOptions,new LinearLayout.LayoutParams(-1,-2));
            choices(chargeOptions,RearCharge.style(prefs),new String[]{"Alpha","拟态电池"},choice -> {
                prefs.edit().putInt(RearCharge.STYLE,choice).apply();
                notifySettings(); render();
            });
            detailRow(chargeOptions,"预览充电动画","点击画面退出",()->showChargeDemo(true,RearCharge.style(prefs)));
            if (prefs.getBoolean(RearCharge.ENABLED,false)) {
                View demo=RearCharge.preview(this,RearCharge.style(prefs),demoLevel);
                var previewLayout=new LinearLayout.LayoutParams(-1,-2);
                previewLayout.setMargins(dp(12),dp(6),dp(12),0);
                demo.setBackgroundColor(0xff000000);
                chargeOptions.addView(demo,previewLayout);
                detailRow(chargeOptions,"预览电量",demoLevel+"% · 示例功率 90 W",()->
                    GlassDialogs.adjustValue(this,"预览电量","仅改变预览，不会修改电池状态。","%",demoLevel,0,100,v->{demoLevel=v;render();}));
            }
            option(chargeOptions,prefs,RearCharge.KEEP,"亮屏时持续显示");
            option(chargeOptions,prefs,RearCharge.AMBIENT,"息屏时静态显示");
            label(chargeOptions,"背屏进入原生息屏显示后暂停动画，电量变化时更新。背屏彻底关闭时不主动点亮，通知优先。",14);
            if (!prefs.getBoolean(RearCharge.ENABLED,false)) {
                chargeOptions.setAlpha(.45f);
                disableRearGroup(chargeOptions);
            }
            label(content,"初次设置：在 LSPosed 中勾选「背屏中心」，重启手机。",14);
            return;
        }
        if (page == REAR_DISPLAY) {
            renderRearDisplay(content,prefs);
            return;
        }
        if (page == GAME_FOLLOW_UP) {
            LinearLayout game = section(content,"触控增强");
            option(game,prefs,GameFollowUp.ENABLED,"触控跟手增强");
            label(game,"在游戏工具箱开启「超级跟手」时，尝试提升到固件支持的最高档。已适配小米 17 Pro Max，需启用「手机管家」作用域。",14);
            label(game,"修改后重新进入游戏，或关闭再开启「超级跟手」。",14);
            renderGameRatio(content,prefs);
            return;
        }
        if (page == DUAL_MOBILE_SIGNAL) {
            LinearLayout mobile = section(content,"状态栏");
            option(mobile,prefs,DualMobileSignal.ENABLED,"启用双排移动网络图标");
            label(content,"双卡时，上排显示当前流量卡的信号，下排显示另一张卡的信号。4G、5G 等标识跟随流量卡。需启用「系统界面」作用域。",14);
            return;
        }
        if (page == CROSS_APP_FREEFORM) {
            LinearLayout freeform = section(content,"应用跳转");
            option(freeform,prefs,CrossAppFreeform.ENABLED,"跨应用跳转时使用小窗");
            label(freeform,"此开关只控制应用间跳转。扇形和蜂巢的启动方式由手势增强单独设置。",14);
            option(freeform,prefs,com.leaf.hyperdragshare.gestures.xposed.CenteredFreeformOptions.ENABLED,
                    "小窗居中打开",true);
            label(freeform,"从手势增强或跨应用跳转打开小窗时，使用系统的居中位置。",14);
            label(freeform,"符合条件的跨应用跳转会使用澎湃原生小窗。初次设置需启用「系统框架」作用域并重启手机。",14);
            return;
        }
        if (page == SIDEBAR) {
            LinearLayout appearance = section(content,"显示方式");
            int[] modes = {Config.SIDEBAR_SYSTEM,Config.SIDEBAR_AUTO,Config.SIDEBAR_HIDDEN};
            int selected = switch (Config.sidebarMode(prefs)) {
                case Config.SIDEBAR_AUTO -> 1;
                case Config.SIDEBAR_HIDDEN -> 2;
                default -> 0;
            };
            choices(appearance,selected,new String[]{"系统显示","自动沉浸","直接隐藏"},new String[]{
                    "由澎湃系统决定侧边条何时显示。",
                    "触摸侧边条原位置才显示，2 秒后自动隐藏。",
                    "保留功能。在原位置向内滑，仍可呼出侧边栏。"
            }, choice -> {
                prefs.edit().putInt(Config.SIDEBAR_MODE,modes[choice]).apply();
                notifySettings();
            });
            label(content,"请先在系统设置开启全局侧边栏。首次启用「手机管家」作用域后，重启手机管家。",14);
            return;
        }
        if (page >= SETTINGS) {
            renderSupport(content,prefs);
            return;
        }
        if (page == 1) {
            LinearLayout gestures = section(content,"手势控制");
            option(gestures,prefs,"tap","启用 mBack");
            View regionsSwitch = option(gestures,prefs,"regions","分区点击");
            if (!prefs.getBoolean("tap",true)) {
                regionsSwitch.setEnabled(false);
                label(gestures,"启用 mBack 后即可配置区域和手势动作。",14);
                return;
            }
            option(gestures,prefs,"mback_haptic","手势触发时震动");
            LinearLayout tests = section(content,"快捷入口");
            detailRow(tests,"试运行扫一扫和付款码","点击后直接打开对应入口，已绑定的应用或页面可长按动作行试运行。",
                    () -> pick("试运行快捷入口",new String[]{"微信付款码","微信扫一扫","支付宝付款码","支付宝扫一扫"},
                            -1,choice -> previewShortcut(Bindings.WECHAT_PAY-choice,"")));
            boolean regions = prefs.getBoolean("regions",false);
            for (int zone=regions?0:3; zone<(regions?3:4); zone++) {
                LinearLayout bindings = section(content,Bindings.ZONES[zone]+"手势");
                for (int gesture=0;gesture<Bindings.SWIPE_DOWN;gesture++) row(bindings,prefs,zone,gesture);
            }
            return;
        }
        if (page == 2) {
            LinearLayout corner = section(content,"单手模式样式");
            boolean expanded = prefs.getBoolean("corner_regions",false);
            RadioGroup styles = choices(corner,prefs.getInt("side",0),new String[]{"系统样式","左下小屏","右下小屏"}, choice -> {
                prefs.edit().putInt("side",choice).apply();
                notifySettings();
            });
            if (expanded) {
                for (int i=0;i<styles.getChildCount();i++) styles.getChildAt(i).setEnabled(false);
                styles.setAlpha(.5f);
            }
            LinearLayout swipe = section(content,"分区下滑");
            option(swipe,prefs,"corner_regions","分区下滑");
            if (expanded) {
                label(swipe,"开启分区下滑后，按下滑位置使用对应的小屏样式。",14);
                for (int zone=0;zone<3;zone++) cornerGesture(swipe,prefs,zone);
            }
            detailRow(section(content,"小屏尺寸"),"缩放比例",Config.cornerSize(prefs)+"% · 左右小屏共用",
                    () -> GlassDialogs.adjustSize(this,Config.cornerSize(prefs),
                            Config.MIN_CORNER_SIZE,Config.MAX_CORNER_SIZE,value -> {
                                prefs.edit().putInt("corner_size",value).apply();
                                notifySettings();
                                render();
                            }));
            return;
        }
        if (page == 3) {
            LinearLayout appearance = section(content,"显示方式");
            int mode = prefs.getBoolean("hide_pill",false) ? 3
                    : prefs.getBoolean("immersive_all",false) ? 2 : prefs.getBoolean("immersive",false) ? 1 : 0;
            displayModes(appearance,mode,new String[]{
                    "由澎湃系统决定底部小白条何时显示。",
                    "桌面自动隐藏，应用内在触摸后短暂显示。",
                    "桌面和应用内都自动淡出，进入应用或触摸白条位置时显示约 2 秒。",
                    "始终隐藏小白条，底部导航手势仍可使用。"
            }, choice -> {
                prefs.edit().putBoolean("hide_pill",choice==3).putBoolean("immersive_all",choice==2)
                        .putBoolean("immersive",choice==1).apply();
                notifySettings();
            });
            return;
        }
        if (page == 4) {
            LinearLayout charging = section(content,"充电动画");
            int style = prefs.getBoolean("charge_lock_only",false)?0:Config.chargeStyle(prefs);
            choices(charging,style,new String[]{"系统原版","经典 Alpha","Alpha 进化"}, choice -> {
                if (style == choice) return;
                prefs.edit().putInt("charge_style",choice).remove("charge_lock_only").apply();
                hint("已保存，重启系统界面后更新锁屏动画");
                notifySettings();
                render();
            });
            if (style!=0 && android.os.Build.VERSION.SDK_INT>=33) {
                detailRow(charging,"预览充电动画","全屏播放，点击画面退出",()->showChargeDemo(false,style));
                View demo=WaveView.sample(this,style==2,demoLevel);
                var layout=new LinearLayout.LayoutParams(-1,dp(148));
                layout.setMargins(dp(12),dp(8),dp(12),0);
                demo.setBackground(rounded(0xff000000,25));
                demo.setClipToOutline(true);
                charging.addView(demo,layout);
                detailRow(charging,"预览电量",demoLevel+"% · 仅用于预览",()->
                    GlassDialogs.adjustValue(this,"预览电量","仅改变预览，不会修改电池状态。","%",demoLevel,0,100,v->{demoLevel=v;render();}));
            }
            View screen = option(charging,prefs,"charge_screen","亮屏插电时也显示");
            screen.setEnabled(style != 0 && android.os.Build.VERSION.SDK_INT >= 33);
            label(charging,"解锁插电时，经典 Alpha 和 Alpha 进化均使用纯黑背景。锁屏动画样式变更后，需重启系统界面。",14);
            return;
        }
        String sleep = "装睡模式";
        LinearLayout screenHold = advancedCard(content);
        addAdvancedToggle(screenHold,ScreenHold.ACTION,sleep,"按电源键熄屏，应用继续运行。\n再按一次电源键亮屏。");
        LinearLayout options = new LinearLayout(this);
        options.setOrientation(LinearLayout.VERTICAL);
        var optionsLayout = new LinearLayout.LayoutParams(-1,-2);
        optionsLayout.setMargins(dp(8),0,dp(8),dp(7));
        options.setBackground(rounded(0x33F5FBFF,17));
        screenHold.addView(options,optionsLayout);
        option(options,prefs,ScreenHold.DOUBLE_TAP,"双击亮回屏幕");
        int minutes = Config.screenHoldMinutes(prefs);
        String duration = minutes == 0 ? "不自动恢复"
                : (minutes < 60 ? "" : minutes / 60 + " 小时 ")
                        + (minutes % 60 == 0 ? "" : minutes % 60 + " 分钟");
        detailRow(options,"定时恢复",minutes == 0 ? duration : "熄屏后 "+duration+"自动亮回",
                () -> GlassDialogs.screenHoldRecovery(this,minutes,value -> {
                    prefs.edit().putInt(Config.SCREEN_HOLD_MINUTES,value).apply();
                    notifySettings();
                    render();
                }));
    }

    private LinearLayout advancedCard(LinearLayout content) {
        LinearLayout card = section(content,null);
        var params = (LinearLayout.LayoutParams) card.getLayoutParams();
        params.bottomMargin = dp(12);
        card.setLayoutParams(params);
        return card;
    }

    private void renderRearDisplay(LinearLayout content,SharedPreferences prefs) {
        boolean enabled = prefs.getBoolean(RearDisplayRules.MASTER,false);
        boolean flipEnabled = prefs.getBoolean(RearDisplayRules.FLIP,false);
        option(section(content,"背屏控制"),prefs,RearDisplayRules.MASTER,"启用背屏显示进化");
        LinearLayout options = new LinearLayout(this);
        options.setOrientation(LinearLayout.VERTICAL);
        content.addView(options,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout switches = section(options,"显示方式");
        option(switches,prefs,RearDisplayRules.SMART,"超智能显示");
        label(switches,"正面朝下放稳后开启系统的背屏息屏显示，拿起或翻回时关闭。亮屏时按系统原有计时进入息屏显示。",14);
        option(switches,prefs,RearDisplayRules.FLIP,"翻转亮背屏");
        label(switches,"朝背屏方向翻转时点亮背屏。",14);
        View reverse = option(switches,prefs,RearDisplayRules.FLIP_BACK_OFF,"翻回时熄屏");
        label(switches,"翻回正面时，熄灭由翻转手势点亮的背屏。",14);

        LinearLayout rules = section(options,"智能开启");
        int mode = prefs.getInt(RearDisplayRules.RULE,RearDisplayRules.ALL_DAY);
        choices(rules,mode,new String[]{"全天生效","跟随勿扰模式","时间段生效"},new String[]{
                "两种背屏行为全天可用。",
                "勿扰开启时暂停，关闭勿扰后恢复。",
                "只在设定的时段内生效。"
        },choice -> {
            prefs.edit().putInt(RearDisplayRules.RULE,choice).apply();
            notifySettings();
            render();
        });
        if (mode == RearDisplayRules.SCHEDULE) {
            int start = RearDisplayRules.minute(prefs.getInt(RearDisplayRules.START,RearDisplayRules.DEFAULT_START));
            int end = RearDisplayRules.minute(prefs.getInt(RearDisplayRules.END,RearDisplayRules.DEFAULT_END));
            rearTimeRow(rules,prefs,"开始时间",RearDisplayRules.START,start,end);
            rearTimeRow(rules,prefs,"结束时间",RearDisplayRules.END,end,start);
            if (start > end) label(rules,"结束时间为次日。",14);
        }
        label(rules,"所选规则同时控制两种背屏行为。关闭总开关可暂停，已选设置会保留。",14);
        if (!enabled) {
            disableRearGroup(options);
            options.setAlpha(.62f);
        } else if (!flipEnabled) {
            reverse.setEnabled(false);
        }
    }

    private void disableRearGroup(View view) {
        view.setEnabled(false);
        if (view instanceof CatalogGlass.SwitchRow) return;
        if (view instanceof android.view.ViewGroup group) {
            for (int i=0;i<group.getChildCount();i++) disableRearGroup(group.getChildAt(i));
        }
    }

    private void rearTimeRow(LinearLayout card,SharedPreferences prefs,String title,String key,int value,int other) {
        String time = String.format(java.util.Locale.ROOT,"%02d:%02d",value/60,value%60);
        detailRow(card,title,time,() -> GlassDialogs.rearTime(this,title,value,other,next -> {
            prefs.edit().putInt(key,next).apply();
            notifySettings();
            render();
        }));
    }

    private FrameLayout createHomeHeader(ScrollView scroll) {
        FrameLayout overlay = new FrameLayout(this);
        View haze = new View(this) {
            private final android.graphics.RenderNode sample = new android.graphics.RenderNode("Home header blur");
            private final android.graphics.Paint mask = new android.graphics.Paint();
            {
                sample.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                        dp(20),dp(20),android.graphics.Shader.TileMode.CLAMP));
                mask.setBlendMode(android.graphics.BlendMode.DST_IN);
            }
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
                sample.setPosition(0,0,w,h);
                mask.setShader(new android.graphics.LinearGradient(0,0,0,h,
                        new int[]{0x00ffffff,0xffffffff,0xffffffff,0x00ffffff},new float[]{0f,.17f,.75f,1f},
                        android.graphics.Shader.TileMode.CLAMP));
            }
            @Override protected void onDraw(android.graphics.Canvas canvas) {
                if (scroll.getScrollY() == 0 || !canvas.isHardwareAccelerated()) return;
                var recording = sample.beginRecording();
                try {
                    recording.translate(-overlay.getLeft(),0);
                    navigationHost.getBackground().draw(recording);
                    recording.translate(scroll.getLeft(),scroll.getTop());
                    scroll.draw(recording);
                } finally {
                    sample.endRecording();
                }
                int layer = canvas.saveLayer(0,0,getWidth(),getHeight(),null);
                canvas.drawRenderNode(sample);
                canvas.drawRect(0,0,getWidth(),getHeight(),mask);
                canvas.restoreToCount(layer);
            }
        };
        overlay.addView(haze,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout title = new LinearLayout(this);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(20),0,dp(20),0);
        title.addView(logo(10),new LinearLayout.LayoutParams(dp(32),dp(32)));
        label(title,"HyperBack",30).setPadding(dp(10),0,0,0);
        overlay.addView(title,new FrameLayout.LayoutParams(-1,dp(56),Gravity.TOP));
        return overlay;
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) refreshAdvancedControls.forEach(Runnable::run);
    }

    private void addAdvancedToggle(LinearLayout list,String action,String title,String description) {
        android.widget.TextView status = new android.widget.TextView(this);
        final class Control {
            final CatalogGlass.SwitchRow toggle = CatalogGlass.toggle(SettingsActivity.this,title,false,
                    enabled -> request(enabled));
            boolean pending;

            void request(Boolean enabled) {
                if (pending) return;
                pending = true;
                toggle.setEnabled(false);
                var command = new android.content.Intent(action).setPackage("android")
                        .addFlags(android.content.Intent.FLAG_RECEIVER_FOREGROUND);
                if (enabled != null) command.putExtra("enabled",enabled.booleanValue());
                sendOrderedBroadcast(command,null,new android.content.BroadcastReceiver() {
                    @Override public void onReceive(android.content.Context context, android.content.Intent reply) {
                        pending = false;
                        int state = getResultCode();
                        toggle.setChecked(state == 1);
                        toggle.setEnabled(state >= 0);
                        status.setText(state < 0 ? (ScreenHold.ACTION.equals(action) ? (android.os.Build.VERSION.SDK_INT<34 ? "需要 Android 14 或更高版本" : "系统服务未响应，请检查系统框架作用域、主用户和系统兼容性") : "暂不可用") : state == ChargingSwitch.OTHER ? "当前为自定义充电设置" : "");
                        status.setVisibility(status.length() == 0 ? View.GONE : View.VISIBLE);
                        if (enabled != null && state < 0) {
                            String detail = getResultData();
                            toast(detail == null ? title+"未能切换，请检查系统框架作用域和解锁状态" : detail);
                            request(null);
                        }
                    }
                },null,-1,null,null);
            }
        }
        Control control = new Control();
        list.addView(control.toggle,new LinearLayout.LayoutParams(-1,-2));
        label(list,description,14).setPadding(dp(14),0,dp(14),dp(8));
        status.setTextSize(13);
        status.setTextColor(0xff787880);
        status.setPadding(dp(14),dp(2),dp(14),dp(12));
        status.setVisibility(View.GONE);
        list.addView(status);
        refreshAdvancedControls.add(() -> control.request(null));
        control.request(null);
    }

    private void requestTile(Class<?> service,String title,int icon) {
        if (android.os.Build.VERSION.SDK_INT < 33) {
            toast("请在控制中心编辑页添加"+title);
            return;
        }
        android.app.StatusBarManager statusBar=getSystemService(android.app.StatusBarManager.class);
        statusBar.requestAddTileService(new android.content.ComponentName(this,service),title,
                android.graphics.drawable.Icon.createWithResource(this,icon),getMainExecutor(),result -> {
                    if (result==android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) toast("已添加"+title);
                    else if (result==android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
                        toast(title+"已在控制中心");
                });
    }

    void drawSettingsBackdrop(android.graphics.Canvas canvas,float x,float y,boolean includeContent) {
        if (settingsFrame == null) return;
        int save = canvas.save();
        navigationHost.getLocationOnScreen(backdropLocation);
        canvas.translate(backdropLocation[0]-x,backdropLocation[1]-y);
        navigationHost.getBackground().draw(canvas);
        if (includeContent && currentScroll != null && tabIndex(page) >= 0) {
            var hostX = backdropLocation[0];
            var hostY = backdropLocation[1];
            currentScroll.getLocationOnScreen(backdropLocation);
            canvas.translate(backdropLocation[0]-hostX,backdropLocation[1]-hostY);
            currentScroll.draw(canvas);
        }
        canvas.restoreToCount(save);
    }

    private static int tabIndex(int page) {
        return switch (page) {
            case 0 -> 0;
            case SETTINGS -> 1;
            case ABOUT -> 2;
            default -> -1;
        };
    }

    private void selectTab(int index) {
        int target = switch (index) {
            case 1 -> SETTINGS;
            case 2 -> ABOUT;
            default -> 0;
        };
        if (target != page) open(target);
    }

    private void renderSupport(LinearLayout content,SharedPreferences prefs) {
        if (page == SETTINGS) {
            LinearLayout tools=section(content,"模块管理");
            link(tools,SCOPES,"按作用域重新加载");
            LinearLayout data=section(content,"数据管理");
            detailRow(data,"备份与恢复","导出配置或合并备份",this::backupMenu);
            LinearLayout debug=section(content,"故障排查");
            link(debug,SAFE,prefs.getBoolean("safe_mode",false)?"已开启":"暂停模块功能以排查问题");
            link(debug,LOGS,prefs.getBoolean("record_logs",false)?"正在记录":"记录、查看与导出");
        } else if (page == ABOUT) {
            LinearLayout card = section(content,"应用信息");
            card.setPadding(dp(16),dp(15),dp(16),dp(12));
            card.addView(logo(20),new LinearLayout.LayoutParams(dp(78),dp(78)));
            label(card,"HyperBack",26);
            String version = "";
            try { version = getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
            catch (android.content.pm.PackageManager.NameNotFoundException ignored) {}
            label(card,"版本 "+version,16);
            label(card,"面向澎湃 OS 的 LSPosed 模块，支持 mBack 手势、扇形与蜂巢菜单、等比单手小屏、小窗、游戏、背屏与充电动画，也可自定义截屏、状态栏和系统桌面。",14);
            label(card,"应用后台保护合并自 AppKeep 1.2。投屏不熄屏合并自 CastScreenKeep 1.1。手势增强基于 MMGG。双排信号、网速、桌面和截屏功能参考 HyperCeiler。玻璃界面使用 Backdrop。搜索和设置布局参考 HyperMax，导航交互参考 LiquidTab。",14);
        } else if (page == SCOPES) {
            LinearLayout list = section(content,"选择作用域");
            String[] summaries = {"系统框架须重启手机后重新加载","系统界面会短暂消失后恢复","关闭小爱进程，下次调用时重新加载","关闭手机管家，下次进入游戏工具箱时重新加载","重载背屏中心，背屏可能短暂熄灭","关闭系统桌面，下次回到桌面时重新加载"};
            for (int i=0;i<Diagnostics.SCOPES.length;i++) {
                int scope = i;
                Button button = rowAction(Diagnostics.SCOPES[i]);
                button.setOnClickListener(v -> GlassDialogs.confirm(this,"重启"+Diagnostics.SCOPES[scope],
                        summaries[scope]+"。此操作需要 Root 授权。",() -> {
                            Diagnostics.record(this,"请求重启 "+Diagnostics.SCOPES[scope]);
                            operations.execute(() -> {
                                try {
                                    Diagnostics.restart(scope);
                                    runOnUiThread(() -> toast("重启命令已发送"));
                                } catch (Exception error) { reportError("重启失败",error); }
                            });
                        }));
                marginBottom(list,button,8);
                label(list,summaries[i],14);
            }
        } else if (page == SAFE) {
            LinearLayout safe = section(content,"启动选项");
            option(safe,prefs,"safe_mode","启用安全模式");
            label(safe,"重启后暂停 HyperBack 的系统功能。设置和日志仍可打开，关闭安全模式后重启即可恢复。",14);
        } else if (page == LOGS) {
            LinearLayout log = section(content,"记录与文件");
            option(log,prefs,"record_logs","记录日志");
            label(log,"导出文件包含应用、LSPosed、导航状态和游戏诊断。测试游戏比例时，开启记录后重启手机。读取系统日志需要 Root 授权。",14);
            link(log,VIEW_LOG,"应用日志与 Xposed 日志");
            View export = action("导出日志");
            export.setOnClickListener(v -> {
                try { startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT_TREE),EXPORT_DIRECTORY); }
                catch (RuntimeException error) { reportError("无法打开目录选择器",error); }
            });
            addPrimary(content,export);
        } else if (page == VIEW_LOG) {
            LinearLayout log = section(content,"日志来源");
            TextView output = new TextView(this);
            View sources = CatalogGlass.logTabs(this,logTab,choice -> {
                logTab=choice;
                readLog(output,choice);
            });
            log.addView(sources,new LinearLayout.LayoutParams(-1,dp(86)));
            output.setTextColor(0xff19191c);
            output.setTextIsSelectable(true);
            output.setTypeface(android.graphics.Typeface.MONOSPACE);
            output.setPadding(dp(10),dp(10),dp(10),dp(10));
            log.addView(output);
            readLog(output,logTab);
        }
    }

    private void readLog(TextView output,int source) {
        output.setText("正在读取…");
        operations.execute(() -> {
            String text;
            try { text = source==0 ? Diagnostics.appLog(this) : Diagnostics.xposedLog(); }
            catch (Exception error) { text="读取失败。"+error.getMessage(); }
            String result = text;
            runOnUiThread(() -> {
                if (output.isAttachedToWindow() && logTab==source) output.setText(result);
            });
        });
    }

    @Override protected void onActivityResult(int request,int result,android.content.Intent data) {
        super.onActivityResult(request,result,data);
        if (request==841 || request==842) { if(result==RESULT_OK && data!=null && data.getData()!=null) transfer(request,data.getData()); return; }
        if (request!=EXPORT_DIRECTORY || result!=RESULT_OK || data==null || data.getData()==null) return;
        android.net.Uri tree=data.getData();
        operations.execute(() -> {
            try {
                String xposed;
                try { xposed=Diagnostics.xposedLog(); }
                catch (Exception error) { xposed="Xposed 日志读取失败。"+error.getMessage(); }
                String system;
                try { system=Diagnostics.systemGameLog(); }
                catch (Exception error) { system="游戏诊断读取失败。"+error.getMessage(); }
                String version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;
                String navigation;
                try { navigation=Diagnostics.navigationState(); }
                catch (Exception error) { navigation="导航状态读取失败。"+error.getMessage(); }
                String report="HyperBack "+version+"\n"+android.os.Build.MODEL+" / "+android.os.Build.DISPLAY
                        +"\n\n导航状态\n"+navigation+"\n\n应用日志\n"+Diagnostics.appLog(this)
                        +"\n\nXposed 日志\n"+xposed+"\n\n游戏和看门狗日志\n"+system;
                var dir=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,
                        android.provider.DocumentsContract.getTreeDocumentId(tree));
                var file=android.provider.DocumentsContract.createDocument(getContentResolver(),dir,"text/plain",
                        "HyperBack-"+System.currentTimeMillis()+".txt");
                if (file==null) throw new java.io.IOException("目录不可写");
                try (var stream=getContentResolver().openOutputStream(file)) {
                    if (stream==null) throw new java.io.IOException("文件不可写");
                    stream.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                runOnUiThread(() -> toast("日志已导出"));
            } catch (Exception error) { reportError("导出失败",error); }
        });
    }

    @Override protected void onDestroy() {
        operations.shutdown();
        super.onDestroy();
    }

    private void toast(String message) { Toast.makeText(this,message,Toast.LENGTH_LONG).show(); }
    private void reportError(String prefix,Exception error) {
        Diagnostics.record(this,prefix+" "+error.getClass().getSimpleName());
        runOnUiThread(() -> toast(prefix+"。"+error.getMessage()));
    }

    private RadioGroup choices(LinearLayout parent,int selected,String[] labels,java.util.function.IntConsumer listener) {
        return choices(parent,selected,labels,null,listener);
    }

    private void displayModes(LinearLayout parent,int selected,String[] descriptions,java.util.function.IntConsumer listener) {
        choices(parent,selected,new String[]{"系统显示","普通沉浸","全界面沉浸","永久隐藏"},descriptions,listener);
    }

    private RadioGroup choices(LinearLayout parent,int selected,String[] labels,String[] descriptions,java.util.function.IntConsumer listener) {
        RadioGroup list = new RadioGroup(this);
        for (int i=0;i<labels.length;i++) {
            RadioButton item = new RadioButton(this);
            item.setId(100+i);
            if (descriptions == null) item.setText(labels[i]);
            else {
                var copy = new android.text.SpannableString(labels[i]+"\n"+descriptions[i]);
                int start = labels[i].length()+1;
                copy.setSpan(new android.text.style.RelativeSizeSpan(.84f),start,copy.length(),0);
                copy.setSpan(new android.text.style.ForegroundColorSpan(0xffa2a2aa),start,copy.length(),0);
                item.setText(copy);
            }
            item.setMinHeight(dp(48));
            int vertical = descriptions == null ? 0 : dp(11);
            item.setPadding(dp(10),vertical,dp(10),vertical);
            item.setButtonTintList(new android.content.res.ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_checked},new int[0]},
                    new int[]{0xff086abd,0xff5e778e}));
            item.setBackground(rowFeedback());
            list.addView(item,new RadioGroup.LayoutParams(-1,-2));
        }
        list.check(100+selected);
        list.setOnCheckedChangeListener((group,id) -> {
            if (id < 100) return;
            listener.accept(id-100);
        });
        parent.addView(list);
        return list;
    }
    private void renderGameRatio(LinearLayout content, SharedPreferences prefs) {
        LinearLayout card = section(content,"游戏画面比例");
        if (!GameRatio.supportedDevice()) {
            label(card,"当前机型未适配游戏画面比例。",14);
            return;
        }
        boolean enabled = prefs.getBoolean(GameRatio.ENABLED,false);
        int preset = prefs.getInt(GameRatio.PRESET,0);
        String width = prefs.getString(GameRatio.WIDTH,"20"), height = prefs.getString(GameRatio.HEIGHT,"9");
        card.addView(CatalogGlass.toggle(this,"游戏画面等比填充",enabled,on ->
                saveGameRatio(prefs,on,preset,width,height)));
        if (enabled) {
            choices(card,preset,new String[]{"系统默认","16:9","21:9","26:9","自定义比例"},choice -> {
                if (choice != preset) saveGameRatio(prefs,true,choice,width,height);
            });
            if (preset == GameRatio.VALUES.length) {
                detailRow(card,"输入宽高比",width+" : "+height,() -> GlassDialogs.gameRatio(this,width,height,
                        (x,y) -> saveGameRatio(prefs,true,preset,x,y)));
            }
        }
        label(card,"需启用「系统框架」和「手机管家」作用域。更改后重启手机，再到游戏工具箱先选「填充展示」，再切回「等比展示」。如已使用其他比例模块，请只保留一个。",14);
    }

    private void saveGameRatio(SharedPreferences prefs, boolean enabled, int preset, String width, String height) {
        float ratio = preset >= 0 && preset < GameRatio.VALUES.length ? GameRatio.VALUES[preset]
                : GameRatio.validated(width,height);
        if (saveRatioStartupState(enabled ? ratio : -1f,prefs.getBoolean(GameRatio.SAFE,false))) {
            hint("已保存，重启手机后更新游戏画面比例");
            prefs.edit().putBoolean(GameRatio.ENABLED,enabled).putInt(GameRatio.PRESET,preset)
                    .putString(GameRatio.WIDTH,width).putString(GameRatio.HEIGHT,height).apply();
        }
        render();
    }

    private boolean saveRatioStartupState(float ratio, boolean safe) {
        try {
            SharedPreferences remote = ((HyperBackApp)getApplication()).ratioPreferences();
            if (remote != null && remote.edit().putFloat(GameRatio.STATE,ratio).putBoolean(GameRatio.SAFE,safe)
                    .putBoolean(GameRatio.RECORD,Config.preferences(this).getBoolean(GameRatio.RECORD,false)).commit()) return true;
        } catch (RuntimeException error) {
            Diagnostics.record(this,"游戏比例配置写入失败："+error);
        }
        toast("无法写入启动配置，请确认 LSPosed 已启用 HyperBack");
        return false;
    }

    private View option(LinearLayout parent, SharedPreferences prefs, String key, String title) {
        return option(parent,prefs,key,title,false);
    }

    private View option(LinearLayout parent, SharedPreferences prefs, String key, String title,boolean fallback) {
        boolean checked = prefs.getBoolean(key,fallback || key.equals("tap") || key.equals("charge_screen") || key.equals(ScreenHold.DOUBLE_TAP)
                || key.equals(RearDisplayRules.FLIP_BACK_OFF) || key.equals(RearCharge.AMBIENT));
        View toggle = CatalogGlass.toggle(this,title,checked,on -> {
            if (checked == on) return;
            if (GameRatio.SAFE.equals(key) && !saveBoot(key,on,"手机")) { render(); return; }
            if (GameRatio.SAFE.equals(key) && prefs.getBoolean(GameRatio.ENABLED,false)) {
                int preset = prefs.getInt(GameRatio.PRESET,0);
                float ratio = preset >= 0 && preset < GameRatio.VALUES.length ? GameRatio.VALUES[preset]
                        : GameRatio.validated(prefs.getString(GameRatio.WIDTH,"20"),prefs.getString(GameRatio.HEIGHT,"9"));
                if (!saveRatioStartupState(ratio,on)) { saveBoot(key,!on,"手机"); render(); return; }
            }
            if ("record_logs".equals(key) && !on) Diagnostics.record(this,"关闭日志");
            prefs.edit().putBoolean(key,on).apply();
            if (GameRatio.RECORD.equals(key)) {
                try {
                    SharedPreferences remote = ((HyperBackApp)getApplication()).ratioPreferences();
                    if (remote != null) remote.edit().putBoolean(GameRatio.RECORD,on).apply();
                } catch (RuntimeException error) {
                    Diagnostics.record(this,"游戏诊断配置写入失败："+error.getClass().getSimpleName());
                }
            }
            if ("record_logs".equals(key) && on) Diagnostics.record(this,"开启日志");
            else if (!"record_logs".equals(key)) Diagnostics.record(this,"更新设置 "+key);
            notifySettings();
            if (key.equals(ThumbPalette.HONEYCOMB) || key.equals(ThumbPalette.LEFT) || key.equals(ThumbPalette.RIGHT) || key.equals(ThumbPalette.AVOID_GAMES)
                    || key.equals(ThumbPalette.ENABLED) || key.equals(CornerRanges.ENABLED) || key.equals("tap") || key.equals("regions") || key.equals("corner_regions") || key.equals("charge_lock_only")
                    || key.equals(RearDisplayRules.MASTER) || key.equals(RearDisplayRules.FLIP)
                    || key.equals(RearCharge.ENABLED) || key.equals(DualMobileSignal.ENABLED)
                    || key.equals(com.leaf.hyperdragshare.gestures.xposed.CenteredFreeformOptions.ENABLED)) render();
        });
        parent.addView(toggle,new LinearLayout.LayoutParams(-1,-2));
        return toggle;
    }
    private void openOriginalGestures() {
        open(ORIGINAL_GESTURES);
    }

    private void thumbCut(LinearLayout parent,SharedPreferences prefs,String key,String title,String description) {
        int value = CornerRanges.clamp(prefs.getInt(key,CornerRanges.DEFAULT));
        detailRow(parent,title,value+" dp",() -> GlassDialogs.adjustValue(this,title,description," dp",value,
                CornerRanges.MIN,CornerRanges.MAX,next -> {
                    prefs.edit().putInt(key,next).apply();
                    notifySettings();
                    render();
                }));
    }

    private void editThumbSlot(SharedPreferences prefs,int slot) {
        String key = ThumbPalette.key(slot);
        int index = ThumbPalette.index(prefs,slot);
        String target = prefs.getString("app_"+key,"");
        int action = Bindings.KEYS[index];
        boolean canTry = Bindings.needsTarget(action) || (action >= Bindings.ALIPAY_SCAN && action <= Bindings.WECHAT_PAY);
        boolean canWindow = action == Bindings.APP || action == Bindings.APP_PAGE;
        boolean window = canWindow && prefs.getBoolean(ThumbPalette.windowKey(slot),false);
        var commands = new java.util.ArrayList<String>();
        commands.add("更换动作");
        commands.add("自定义名称");
        commands.add("交换位置");
        if (canWindow) commands.add("启动方式 · "+(window ? "原生小窗" : "全屏"));
        if (canTry) commands.add("试运行");

        pick(ThumbPalette.name(prefs,slot),commands.toArray(new String[0]),-1,selected -> {
            switch (selected) {
                case 0 -> {
                    String[] labels = java.util.Arrays.stream(ThumbPalette.CHOICES)
                            .mapToObj(choice -> Bindings.ACTIONS[choice]).toArray(String[]::new);
                    int current = java.util.Arrays.asList(labels).indexOf(Bindings.ACTIONS[index]);
                    pick("选择快捷动作",labels,current,choice -> configureShortcut(prefs,key,ThumbPalette.CHOICES[choice]));
                }
                case 1 -> renameThumbSlot(prefs,slot);
                case 2 -> moveThumbSlot(prefs,slot);
                default -> {
                    if (canWindow && selected == 3) {
                        pick("启动方式",new String[]{"全屏","原生小窗"},window ? 1 : 0,choice -> {
                            prefs.edit().putBoolean(ThumbPalette.windowKey(slot),choice == 1).apply();
                            notifySettings();
                            render();
                        });
                    } else if (canTry) {
                        if (!ShortcutActions.launch(this,action,target,window))
                            toast(window ? "无法以小窗打开此应用" : "无法打开快捷入口");
                    }
                }
            }
        });
    }

    private record ThumbSlot(int action,String target,String name,boolean window) {}

    private void moveThumbSlot(SharedPreferences prefs,int slot) {
        int first = slot < ThumbPalette.COUNT ? 0 : ThumbPalette.COUNT;
        int count = first == 0 ? ThumbPalette.COUNT : ThumbPalette.HONEYCOMB_COUNT;
        String[] labels = new String[count];
        var items = new java.util.ArrayList<ThumbSlot>(count);
        for (int i = 0; i < count; i++) {
            int position = first+i;
            labels[i] = "第 "+(i+1)+" 项 · "+ThumbPalette.name(prefs,position);
            items.add(new ThumbSlot(ThumbPalette.index(prefs,position),
                    prefs.getString("app_"+ThumbPalette.key(position),""),
                    prefs.getString(ThumbPalette.nameKey(position),""),
                    prefs.getBoolean(ThumbPalette.windowKey(position),false)));
        }
        pick("交换位置",labels,slot-first,choice -> {
            if (choice == slot-first) return;
            HoneycombSlotLayout.swap(items,slot-first,choice);
            var editor = prefs.edit();
            for (int i : new int[]{slot-first,choice}) {
                int position = first+i;
                ThumbSlot item = items.get(i);
                editor.putInt(ThumbPalette.key(position),item.action)
                        .putString("app_"+ThumbPalette.key(position),item.target)
                        .putString(ThumbPalette.nameKey(position),item.name)
                        .putBoolean(ThumbPalette.windowKey(position),item.window);
            }
            editor.apply();
            notifySettings();
            render();
        });
    }

    private void renameThumbSlot(SharedPreferences prefs,int slot) {
        String key = ThumbPalette.nameKey(slot);
        EditText field = new EditText(this);
        field.setSingleLine();
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
        field.setHint("留空使用动作名称");
        field.setText(prefs.getString(key,""));
        LinearLayout content = new LinearLayout(this);
        content.setPadding(dp(20),0,dp(20),0);
        content.addView(field,new LinearLayout.LayoutParams(-1,-2));
        new android.app.AlertDialog.Builder(this).setTitle("自定义名称").setView(content)
                .setNegativeButton("取消",null).setPositiveButton("保存",(dialog,button) -> {
                    prefs.edit().putString(key,field.getText().toString().strip()).apply();
                    notifySettings();
                    render();
                }).show();
    }

    private void previewThumb(SharedPreferences prefs,boolean honeycomb) {
        FrameLayout panel = new FrameLayout(this);
        int panelHeight = dp(honeycomb ? 323 : 228);
        panel.setMinimumHeight(panelHeight);
        float density = getResources().getDisplayMetrics().density;
        int count = honeycomb ? ThumbPalette.HONEYCOMB_COUNT : ThumbPalette.COUNT;
        int offset = honeycomb ? ThumbPalette.COUNT : 0;
        var fan = honeycomb ? new ThumbFanLayout((float)dp(275),panelHeight,density,1,count)
                : new ThumbFanLayout(1,dp(250),panelHeight,density,count);
        ThumbGlass[] cards = new ThumbGlass[count];
        for (int i = 0; i < cards.length; i++) {
            int position = i;
            ThumbGlass card = new ThumbGlass(this,ThumbPalette.name(prefs,offset+i));
            cards[i] = card;
            FrameLayout.LayoutParams row = new FrameLayout.LayoutParams(
                    Math.round(fan.cardWidth),Math.round(fan.cardHeight));
            row.leftMargin = Math.round(fan.x[i]-fan.cardWidth/2);
            row.topMargin = Math.round(fan.y[i]-fan.cardHeight/2);
            panel.addView(card,row);
            card.setOnClickListener(view -> {
                for (int j = 0; j < cards.length; j++) cards[j].highlight(position == j);
            });
        }
        var dialog = new android.app.AlertDialog.Builder(this).setTitle(honeycomb ? "蜂巢预览" : "拇指快捷盘预览").setView(panel)
                .setPositiveButton("完成",null).create();
        dialog.setOnShowListener(ignored -> {
            cards[0].highlight(true);
            for (int i = 0; i < cards.length; i++) cards[i].reveal(i,1);
        });
        dialog.show();
    }

    private void configureShortcut(SharedPreferences prefs,String key,int choice) {
        int action = Bindings.KEYS[choice];
        if (action == Bindings.APP || action == Bindings.APP_PAGE) pickApp(prefs,key,choice);
        else if (action == Bindings.MINI_PROGRAM) pickMiniProgram(prefs,key,choice);
        else saveShortcut(prefs,key,choice,"");
    }

    private void previewShortcut(int action,String target) {
        if (!ShortcutActions.launch(this,action,target)) {
            Diagnostics.record(this,"试运行失败 · 动作 "+action);
            toast("无法打开快捷入口，请检查应用或链接");
        }
    }

    private String shortcutLabel(SharedPreferences prefs,String key,int choice) {
        int action = Bindings.KEYS[choice];
        String target = prefs.getString("app_"+key,"");
        if (target.isEmpty() || (action != Bindings.APP && action != Bindings.APP_PAGE)) return Bindings.ACTIONS[choice];
        android.content.ComponentName component = android.content.ComponentName.unflattenFromString(target);
        String pkg = component == null ? target : component.getPackageName();
        try {
            var manager = getPackageManager();
            var app = manager.getApplicationInfo(pkg,0);
            return Bindings.ACTIONS[choice].replace("…","")+" · "+app.loadLabel(manager);
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
            return Bindings.ACTIONS[choice]+" · 应用未安装";
        }
    }

    private void pickApp(SharedPreferences prefs,String key,int index) {
        boolean pages = Bindings.KEYS[index] == Bindings.APP_PAGE;
        String saved = prefs.getInt(key,-1) == index ? prefs.getString("app_"+key,"") : "";
        ActivityPicker.open(this,pages,saved,target -> saveShortcut(prefs,key,index,target));
    }

    private void pickMiniProgram(SharedPreferences prefs,String key,int index) {
        String saved = prefs.getString("app_"+key,"");
        EditText input = new EditText(this);
        input.setHint("粘贴小程序 URL Scheme 或 URL Link");
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        if (ShortcutActions.miniProgram(saved) != null) input.setText(saved);
        LinearLayout field = new LinearLayout(this);
        field.setPadding(dp(20),dp(8),dp(20),0);
        field.addView(input,new LinearLayout.LayoutParams(-1,-2));
        var dialog = new android.app.AlertDialog.Builder(this).setTitle("微信小程序链接")
                .setView(field).setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        dialog.show();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            android.net.Uri link = ShortcutActions.miniProgram(input.getText().toString());
            if (link == null) {
                input.setError(input.getText().toString().trim().startsWith("#小程序://")
                        ? "这是微信站内分享短链，请使用小程序 URL Scheme 或 URL Link"
                        : "请粘贴微信提供的小程序跳转链接");
                return;
            }
            dialog.dismiss();
            saveShortcut(prefs,key,index,link.toString());
        });
    }

    private void saveShortcut(SharedPreferences prefs,String key,int index,String target) {
        prefs.edit().putInt(key,index).putString("app_"+key,target).apply();
        notifySettings();
        render();
    }
    private TextView label(LinearLayout parent, String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(size == 14 ? 0xff787880 : 0xff161619);
        if (size > 14) view.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        int inset = parent.getBackground() instanceof GlassSurface ? dp(12) : 0;
        view.setPadding(inset,dp(size == 16 ? 16 : 4),inset,dp(6));
        parent.addView(view);
        return view;
    }
    private void cornerGesture(LinearLayout parent,SharedPreferences prefs,int zone) {
        String title = Bindings.ZONES[zone]+"下滑";
        Button button = rowAction(title+"　·　"+Bindings.ACTIONS[Bindings.cornerIndex(prefs,zone)]);
        int[] indices = java.util.stream.IntStream.range(0,Bindings.KEYS.length)
                .filter(i -> Bindings.available(i,Bindings.SWIPE_DOWN)).toArray();
        String[] labels = new String[indices.length];
        int selected = -1;
        for (int i=0;i<indices.length;i++) {
            labels[i]=Bindings.ACTIONS[indices[i]];
            if (indices[i]==Bindings.cornerIndex(prefs,zone)) selected=i;
        }
        final int checked = selected;
        button.setOnClickListener(v -> pick(title,labels,checked,position -> {
            prefs.edit().putInt(Bindings.cornerKey(zone),indices[position]).apply();
            notifySettings();
            button.setText(title+"　·　"+labels[position]);
        }));
        parent.addView(button,new LinearLayout.LayoutParams(-1,-2));
    }

    private void row(LinearLayout parent, SharedPreferences prefs, int zone, int gesture) {
        Button button = rowAction("");
        button.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
        button.setPadding(dp(14),dp(6),dp(14),dp(6));
        button.setMinHeight(dp(48));
        String title = Bindings.GESTURES[gesture];
        String key = Bindings.key(zone,gesture);
        Runnable refresh = () -> button.setText(title+"　·　"+shortcutLabel(prefs,key,Bindings.index(prefs,zone,gesture)));
        refresh.run();
        button.setOnLongClickListener(view -> {
            int action = Bindings.KEYS[Bindings.index(prefs,zone,gesture)];
            if (!Bindings.needsTarget(action) && !(action >= Bindings.ALIPAY_SCAN && action <= Bindings.WECHAT_PAY)) return false;
            previewShortcut(action,prefs.getString("app_"+key,""));
            return true;
        });
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<Integer> indices = new java.util.ArrayList<>();
        indices.add(Bindings.SYSTEM_INDEX);
        labels.add(Bindings.ACTIONS[Bindings.SYSTEM_INDEX]);
        for (int i = 0; i < Bindings.KEYS.length; i++) {
            if (i == Bindings.SYSTEM_INDEX || !Bindings.available(i,gesture)) continue;
            indices.add(i);
            labels.add(Bindings.ACTIONS[i]);
        }
        button.setOnClickListener(v -> pick(Bindings.ZONES[zone]+" · "+title,
                labels.toArray(new String[0]),indices.indexOf(Bindings.index(prefs,zone,gesture)),position -> {
            int choice = indices.get(position);
            int code = Bindings.KEYS[choice];
            if (code == Bindings.APP || code == Bindings.APP_PAGE) {
                pickApp(prefs,Bindings.key(zone,gesture),choice);
                return;
            }
            if (code == Bindings.MINI_PROGRAM) {
                pickMiniProgram(prefs,Bindings.key(zone,gesture),choice);
                return;
            }
            prefs.edit().putInt(Bindings.key(zone,gesture),choice).apply();
            refresh.run();
            notifySettings();
        }));
        parent.addView(button,new LinearLayout.LayoutParams(-1,-2));
    }
    private void pick(String title,String[] items,int selected,java.util.function.IntConsumer select) {
        GlassDialogs.choose(this,title,items,selected,select);
    }

    private void notifySettings() {
        String group = switch(page) {
            case REAR_DISPLAY -> "posture";
            case REAR_CHARGE -> "rear_power";
            case DUAL_MOBILE_SIGNAL -> "signal";
            case 4 -> "front_power";
            default -> null;
        };
        getContentResolver().notifyChange(group == null ? Config.URI : Config.topic(group), null);
    }
    private void hint(String message) {
        if (changeToast!=null) changeToast.cancel();
        changeToast=Toast.makeText(this,message,Toast.LENGTH_SHORT);
        changeToast.show();
    }

    private static void writeBoot(SharedPreferences.Editor editor,String key,Object value) {
        if(DockBridge.HIDE_CLEAR.equals(key) && value instanceof Integer mode) {
            editor.putBoolean(DockBridge.HIDE_CLEAR,mode==1).putBoolean(DockBridge.NO_CLEAR,mode==2);
        } else if(value instanceof String str) editor.putString(key,str);
        else if(value instanceof Integer n) editor.putInt(key,n);
        else editor.putBoolean(key,(Boolean)value);
    }

    private boolean saveBoot(String key,Object value,String scope) {
        try {
            var remote=((HyperBackApp)getApplication()).mmggPreferences();
            if (remote == null) {
                hint("未保存，HyperBack 尚未连接 LSPosed");
                return false;
            }
            var e=remote.edit();
            writeBoot(e,key,value);
            if (e.commit()) {
                hint("已保存，重启"+scope+"后生效");
                return true;
            }
            Diagnostics.record(this,"LSPosed 未确认写入 "+key);
            hint("未保存，LSPosed 未确认写入");
        } catch(RuntimeException error) {
            Diagnostics.record(this,"启动设置写入失败 "+key+" "+error.getClass().getSimpleName());
            hint("未保存，读取或写入启动配置失败");
        }
        return false;
    }

    private void changeBoot(String key,Object value) {
        String target=(key.startsWith("shot_")||key.startsWith("home_"))?"手机":key.startsWith("net_")?"系统界面":"系统桌面";
        if(saveBoot(key,value,target)) {
            var edit=Config.preferences(this).edit();
            writeBoot(edit,key,value);
            edit.apply();
            if(key.startsWith("home_")){
                String path=key.equals("home_dock_unlock_style")?"string/":"pref/";
                getContentResolver().notifyChange(android.net.Uri.parse("content://dev.hyperback.gestures.config/dock/"+path+"prefs_key_"+key),null);
            }
        }
        render();
    }

    private void flag(LinearLayout box,String key,String title,boolean fallback) {
        box.addView(CatalogGlass.toggle(this,title,Config.preferences(this).getBoolean(key,fallback),
                on->changeBoot(key,on)),new LinearLayout.LayoutParams(-1,-2));
    }

    private void adjust(LinearLayout box,String key,String title,String unit,int initial,int min,int max) {
        int current=Config.preferences(this).getInt(key,initial);
        int bias=key.equals("net_hc_vertical_offset")?40:0;
        detailRow(box,title,(current-bias)+unit,()->GlassDialogs.adjustValue(this,title,
            "可拖动滑杆或点击数字输入。",unit,current-bias,min-bias,max-bias,v->changeBoot(key,v+bias)));
    }

    private void select(LinearLayout box,String key,String title,int fallback,String... items) {
        int base=key.equals("net_hc_icon")||key.equals("net_hc_align")?1:0;
        int index=Math.max(0,Math.min(items.length-1,Config.preferences(this).getInt(key,fallback)-base));
        detailRow(box,title,items[index],()->pick(title,items,index,v->{if(v!=index) changeBoot(key,v+base);}));
    }

    private void renderTools(LinearLayout content,SharedPreferences p) {
        if(page==FIND || page==ACTIVE) { directory(content,p);return; }
        if(page==CAPTURE) {
            LinearLayout box=section(content,"系统框架");
            flag(box,"shot_fast","秒截图",false);
            label(box,"同时按下电源键和音量下键时，省去组合键等待。",14);
            flag(box,"shot_allow","允许截屏",false);
            label(box,"允许系统截屏包含受保护窗口，截图可能含有敏感信息。仅在需要时开启，不改变录屏和投屏权限。部分系统和受保护视频仍可能黑屏。",14);
            label(content,"勾选系统框架后重启手机。",14);
        } else if(page==RECENTS) {
            LinearLayout box=section(content,"系统桌面");
            String[] modes={"默认","隐藏（保留清理功能）","关闭（移除清理功能）"};
            int mode=DockBridge.clearMode(p);
            detailRow(box,"最近任务清理按钮",modes[mode],()->pick("最近任务清理按钮",modes,mode,v->{
                if(v!=mode) changeBoot(DockBridge.HIDE_CLEAR,v);
            }));
            label(box,"仅调整清理按钮，不影响内存信息。需勾选系统框架和系统桌面，更新后重启手机。",14);
        } else if(page==DOCK) {
            LinearLayout icons=section(content,"系统桌面");
            flag(icons,"home_dock_unlock_hotseat","解锁底栏图标数量限制",false);
            flag(icons,"home_dock_icon_title","显示应用标题",false);
            LinearLayout box=section(content,"Dock 栏背景");
            flag(box,"home_dock_bg_custom_enable","添加 Dock 栏背景",false);
            label(box,"适用于澎湃 OS 4。需勾选系统框架、系统桌面和系统界面，更新后重启手机。",14);
            if(p.getBoolean("home_dock_bg_custom_enable",false)) {
                String[] names={"上浮轻落","纵深翻入","向右泊出","斜向进入","泰然处之","透视折叠","弹性形变","重力势能"};
                String[] values={"daybreak","depth_flip","gale","orbit_sweep","ripple","perspective_fold","capsule_fission","auto_aim"};
                int cur=Math.max(0,java.util.Arrays.asList(values).indexOf(p.getString("home_dock_unlock_style","daybreak")));
                detailRow(box,"Dock 栏解锁入场动画",names[cur],()->pick("Dock 栏解锁入场动画",names,cur,v->{
                    if(v!=cur)changeBoot("home_dock_unlock_style",values[v]);
                }));
                String[] modes={"高级材质","柔光玻璃"};
                int mode=p.getInt("home_dock_add_blur",1)==3?1:0;
                detailRow(box,"Dock 栏背景样式",modes[mode],()->pick("Dock 栏背景样式",modes,mode,v->{
                    if(v!=mode)changeBoot("home_dock_add_blur",v==1?3:1);
                }));
                adjust(box,"home_dock_bg_opacity","不透明度","%",100,0,100);
                adjust(box,"home_dock_bg_height","高度"," dp",150,0,300);
                adjust(box,"home_dock_bg_margin_horizontal","水平边距"," dp",25,0,160);
                adjust(box,"home_dock_bg_margin_bottom","底部边距"," dp",15,0,150);
                adjust(box,"home_dock_bg_radius","圆角"," dp",30,0,60);
            }
        } else if(page==SPEED) {
            LinearLayout box=section(content,"系统界面");
            flag(box,"net_on","自定义网速指示器",false);
            label(box,"请先在系统状态栏设置中开启实时网速。仅在指示器可见时更新。",14);
            if(!p.getBoolean("net_on",false)) return;
            int style=p.getInt("net_hc_style",0);
            LinearLayout display=section(content,"显示内容");
            select(display,"net_hc_style","显示方式",0,"系统默认","总网速单行","总网速双排","上传下载单行","上传下载双排");
            if(style>=3) {
                select(display,"net_hc_icon","方向图标",2,"不显示","▲ ▼","▴ ▾","☗ ⛊","↑ ↓","⇧ ⇩");
                flag(display,"net_hc_swap_places","图标放在数值前",false);
            }
            flag(display,"net_hc_sec_unit","隐藏 B/s",false);
            adjust(display,"net_hc_update_spacings","刷新间隔"," × 0.1 秒",40,10,100);
            flag(display,"net_hc_hide","隐藏慢速",false);
            if(p.getBoolean("net_hc_hide",false)) {
                if(style>=3) flag(display,"net_hc_hide_all","仅上下行均为慢速时隐藏",false);
                adjust(display,"net_hc_hide_slow","慢速阈值"," KB/s",64,1,2048);
            }
            LinearLayout font=section(content,"文字与布局");
            flag(font,"net_hc_font_size_enable","自定义字号",false);
            if(p.getBoolean("net_hc_font_size_enable",false))
                adjust(font,"net_hc_font_size","字号",style==1||style==3?" dp":" × 0.5 dp",13,8,40);
            select(font,"net_hc_font_style","字重",0,"系统默认","常规","加粗");
            if(style!=0) select(font,"net_hc_align","对齐",1,"系统默认","靠左","居中","靠右");
            if(style==2||style==4) adjust(font,"net_hc_spacing_margin","行距"," × 5%",16,14,22);
            adjust(font,"net_hc_fixedcontent_width","固定宽度（10 为自动）"," dp",10,10,150);
            adjust(font,"net_hc_left_margin","左边距"," × 0.5 dp",0,0,16);
            adjust(font,"net_hc_right_margin","右边距"," × 0.5 dp",0,0,16);
            adjust(font,"net_hc_vertical_offset","垂直偏移"," × 0.1 dp",40,0,80);
        }
    }

    private void directory(LinearLayout content,SharedPreferences p) {
        boolean search=page==FIND;
        EditText input=new EditText(this);
        if(search) {
            input.setHint("搜索功能，例如 扫码、网速、背屏");
            input.setSingleLine();input.setTextSize(16);input.setTextColor(0xff17171a);
            input.setHintTextColor(0xff85858c);input.setBackground(rounded(0xffffffff,24));
            input.setPadding(dp(18),dp(12),dp(18),dp(12));input.setText(searchText);
            content.addView(input,new LinearLayout.LayoutParams(-1,dp(54)));
        } else label(content,"按已保存的配置列出，实际加载取决于机型、作用域和重启状态。",14);
        LinearLayout rows=section(content,search?"匹配的功能":"已开启的配置");
        Runnable update=()->{
            rows.removeAllViews();
            String query=input.getText().toString().strip().toLowerCase(java.util.Locale.ROOT);
            if(search) searchText=input.getText().toString();
            indexFeatures(p,(id,summary,active)->{
                if((search||active)&&(titles[id]+summary).toLowerCase(java.util.Locale.ROOT).contains(query))
                    detailRow(rows,titles[id],summary,()->open(id));
            });
            if(rows.getChildCount()==0) label(rows,search?"没有找到匹配的功能":"暂无已开启的配置",15);
        };
        update.run();
        if(search) input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){update.run();}
        });
    }
    private interface FeatureIndex {void add(int id,String summary,boolean active);}
    private void indexFeatures(SharedPreferences p,FeatureIndex i){
            i.add(1,"小白条 · 点击、长按、震动、微信、支付宝、扫码、手电筒",p.getBoolean("tap",true));
            if(android.os.Build.VERSION.SDK_INT>=33) {
                i.add(ORIGINAL_GESTURES,"底角斜滑、扇形、蜂巢、快捷方式、启动方式",gestureConfigured());
            } else i.add(THUMB_PALETTE,"快捷动作",p.getBoolean(ThumbPalette.ENABLED,false));
            i.add(THUMB_RANGES,"侧滑返回、上滑裁切",p.getBoolean(CornerRanges.ENABLED,false));
            i.add(2,"单手小屏与分区下滑",p.getInt("side",0)!=0||p.getBoolean("corner_regions",false));
            i.add(CAPTURE,"秒截图、允许截屏",p.getBoolean("shot_fast",false)||p.getBoolean("shot_allow",false));
            i.add(CROSS_APP_FREEFORM,"跨应用小窗、居中打开",p.getBoolean(CrossAppFreeform.ENABLED,false));
            i.add(GAME_FOLLOW_UP,"触控、游戏画面比例",p.getBoolean(GameFollowUp.ENABLED,false)||p.getBoolean(GameRatio.ENABLED,false));
            i.add(DOCK,"Dock 栏背景、应用标题、底栏图标",p.getBoolean("home_dock_bg_custom_enable",false)||p.getBoolean("home_dock_unlock_hotseat",false)||p.getBoolean("home_dock_icon_title",false));
            i.add(RECENTS,"隐藏或关闭最近任务清理键",DockBridge.clearMode(p)!=0);
            i.add(SPEED,"状态栏、上传下载、实时网速",p.getBoolean("net_on",false));
            i.add(DUAL_MOBILE_SIGNAL,"状态栏、双卡、4G、5G",p.getBoolean(DualMobileSignal.ENABLED,false));
            i.add(3,"底部导航、沉浸",p.getBoolean("hide_pill",false)||p.getBoolean("immersive",false)||p.getBoolean("immersive_all",false));
            i.add(SIDEBAR,"隐藏侧边栏",Config.sidebarMode(p)!=0);
            i.add(4,"正面充电动画、Alpha",!p.getBoolean("charge_lock_only",false)&&Config.chargeStyle(p)!=0);
            i.add(REAR_CHARGE,"背屏充电、Alpha、拟态电池、息屏静态显示",p.getBoolean(RearCharge.ENABLED,false));
            i.add(REAR_SCREEN,"背屏触控映射、王者小地图、摇杆、禁用背屏长按换壁纸",p.getBoolean(RearFlip.LOCK_WALLPAPER,false));
            i.add(REAR_DISPLAY,"超智能显示、翻转亮背屏、勿扰",p.getBoolean(RearDisplayRules.MASTER,false));
            i.add(5,"装睡、定时恢复、双击亮屏",false);
            i.add(ENERGY,"充电与电池、80% 电池保护",false);
            i.add(UI_GROUP,"控制中心、快捷磁贴",false);
            i.add(KEEP,"防划卡、最近任务清理、增强保活、后台冻结",!protectedPackages(p).isEmpty());
            i.add(FRAMEWORK,"投屏不熄屏 · 无线投屏时保持亮屏",p.getBoolean(CastScreenKeep.ENABLED,false));
            i.add(FRAMEWORK,"超级开发者、USB 调试",false);
            i.add(LOGS,"导出日志",p.getBoolean("record_logs",false));
            i.add(SAFE,"安全模式",p.getBoolean("safe_mode",false));
            i.add(SCOPES,"重启作用域",false);
    }

    private EditText homeSearch;
    private void homeMenu(LinearLayout content,SharedPreferences prefs){
        LinearLayout bar=section(content,null);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(15),0,dp(4),0);
        ImageView magnifier=new ImageView(this);
        magnifier.setImageResource(android.R.drawable.ic_menu_search);
        magnifier.setColorFilter(0xff888890);
        bar.addView(magnifier,new LinearLayout.LayoutParams(dp(22),dp(22)));
        EditText input=homeSearch=new EditText(this);
        input.setSingleLine();input.setTextSize(16);input.setBackground(null);
        input.setOnEditorActionListener((v,action,event)->{
            if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);return true;
        });
        input.setTextColor(0xff19191b);input.setHintTextColor(0xff85858e);
        input.setHint("搜索功能");input.setPadding(dp(9),0,0,0);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        input.setText(searchText);input.setSelection(searchText.length());
        bar.addView(input,new LinearLayout.LayoutParams(0,dp(50),1));
        TextView clear=new TextView(this);
        clear.setText("取消");clear.setTextColor(0xff176af5);clear.setTextSize(15);
        clear.setGravity(Gravity.CENTER);
        bar.addView(clear,new LinearLayout.LayoutParams(dp(58),dp(48)));
        clear.setOnClickListener(v->{
            input.setText("");input.clearFocus();
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        });
        LinearLayout results=section(content,null);
        ((LinearLayout.LayoutParams)results.getLayoutParams()).topMargin=dp(12);
        LinearLayout menu=new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);content.addView(menu);
        LinearLayout top=section(menu,null);
        ((LinearLayout.LayoutParams)top.getLayoutParams()).topMargin=dp(12);
        TextView status=homeEntry(top,ACTIVE,android.R.drawable.ic_menu_agenda,0xff00816d);
        Runnable refresh=()->{
            if(page!=0)return;
            int[] count={0};
            indexFeatures(prefs,(id,summary,on)->{if(on)count[0]++;});
            status.setText((HyperBackApp.connected()?"LSPosed 已连接":"LSPosed 未连接")+"  ·  已开启 "+count[0]+" 项");
        };
        refresh.run();
        refreshAdvancedControls.add(refresh);
        status.postDelayed(refresh,900);
        LinearLayout core=section(menu,"核心功能");
        homeEntry(core,INPUTS,android.R.drawable.ic_menu_edit,0xff126cd6);
        homeEntry(core,WINDOWS,android.R.drawable.ic_menu_agenda,0xff7353bd);
        homeEntry(core,REAR_SCREEN,android.R.drawable.ic_menu_camera,0xff16798c);
        homeEntry(core,ENERGY,android.R.drawable.ic_lock_idle_charging,0xff14814d);
        LinearLayout system=section(menu,"系统增强");
        homeEntry(system,LAUNCHER,android.R.drawable.ic_menu_sort_by_size,0xffb45412);
        homeEntry(system,UI_GROUP,android.R.drawable.ic_menu_view,0xff1869ac);
        homeEntry(system,FRAMEWORK,android.R.drawable.ic_menu_manage,0xff475a79);
        Runnable filter=()->{
            if(page!=0 || homeSearch!=input)return;
            searchText=input.getText().toString();
            String key=searchText.strip().toLowerCase(java.util.Locale.ROOT).replace(" ","");
            boolean searching=!key.isEmpty() || input.hasFocus();
            backNavigation.setEnabled(searching);
            clear.setVisibility(searching?View.VISIBLE:View.GONE);
            menu.setVisibility(searching?View.GONE:View.VISIBLE);
            results.setVisibility(searching?View.VISIBLE:View.GONE);
            results.removeAllViews();
            if(!searching)return;
            if(key.isEmpty())label(results,"常用功能",14);
            indexFeatures(prefs,(id,summary,active)->{
                String name=(titles[id]+summary).toLowerCase(java.util.Locale.ROOT).replace(" ","");
                if(key.isEmpty()?id==1||id==CAPTURE||id==REAR_CHARGE||id==DOCK:name.contains(key))
                    detailRow(results,titles[id],summary,()->open(id));
            });
            if(results.getChildCount()==0)label(results,"未找到相关功能，试试「背屏」或「网速」",15);
        };
        input.setOnFocusChangeListener((v,f)->filter.run());
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){filter.run();}
        });
        filter.run();
    }

    private TextView homeEntry(LinearLayout card,int id,int icon,int color){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rowFeedback());
        row.setPadding(dp(13),dp(7),dp(12),dp(7));
        row.setMinimumHeight(dp(54));
        android.widget.ImageView badge=new android.widget.ImageView(this);
        badge.setImageResource(icon);
        badge.setColorFilter(color);
        android.graphics.drawable.GradientDrawable jelly=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            new int[]{0xfffdfeff,(color&0xffffff)|0x17000000,(color&0xffffff)|0x42000000});
        jelly.setCornerRadius(dp(11));jelly.setStroke(1,(color&0xffffff)|0x37000000);
        badge.setBackground(jelly);
        badge.setPadding(dp(5),dp(5),dp(5),dp(5));
        row.addView(badge,new LinearLayout.LayoutParams(dp(32),dp(32)));
        TextView text=new TextView(this);
        text.setText(titles[id]);text.setTextSize(id==ACTIVE?14:16);
        text.setTextColor(id==FIND?0xff77777e:0xff17171a);
        text.setPadding(dp(12),0,dp(5),0);
        row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(new Glyph(this,Glyph.NEXT,0xffa2a2aa),new LinearLayout.LayoutParams(dp(17),dp(17)));
        row.setOnClickListener(v->open(id));
        card.addView(row,new LinearLayout.LayoutParams(-1,-2));
        return text;
    }

    private java.util.Set<String> protectedPackages(SharedPreferences prefs){
        var all=new java.util.HashSet<>(ProtectionModule.apps(prefs,ProtectionModule.TASK));
        all.addAll(ProtectionModule.apps(prefs,ProtectionModule.LIVE));
        return all;
    }

    private void keepPage(LinearLayout content,SharedPreferences prefs){
        label(content,"防划卡可防止从最近任务划掉或一键清理。增强保活会提高进程优先级、减少后台冻结，可能增加耗电。",14);
        label(content,"仅本体只保护桌面入口任务和主进程。全部活动包含小程序、独立网页和子进程。请停用独立版 AppKeep。",14);
        EditText search=new EditText(this);
        search.setSingleLine();search.setHint("搜索应用名称或包名");search.setTextSize(16);
        search.setTextColor(0xff161619);search.setHintTextColor(0xff787880);
        search.setBackground(rounded(0xffffffff,22));search.setPadding(dp(16),0,dp(16),0);
        var lp=new LinearLayout.LayoutParams(-1,dp(50));lp.topMargin=dp(12);content.addView(search,lp);
        Button filter=rowAction("正在加载应用…");filter.setEnabled(false);content.addView(filter);
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);content.addView(list);
        new Thread(()->{
            var names=new java.util.HashMap<String,String>();
            var roots=new java.util.HashMap<String,java.util.Set<String>>();
            try {
                var pm=getPackageManager();
                var query=new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER);
                for(var info:pm.queryIntentActivities(query,0)){
                    String pkg=info.activityInfo.packageName;
                    var launchers=roots.computeIfAbsent(pkg,k->new java.util.HashSet<>());
                    launchers.add(info.activityInfo.name);
                    if(info.activityInfo.targetActivity!=null)launchers.add(info.activityInfo.targetActivity);
                    if(!pkg.equals(getPackageName()))names.putIfAbsent(pkg,info.loadLabel(pm).toString());
                }
            }catch(RuntimeException e){android.util.Log.w("AppKeep","App list unavailable",e);}
            names.putIfAbsent("com.tencent.mm","微信");
            var saved=protectedPackages(prefs);
            for(String pkg:saved)names.putIfAbsent(pkg,"未找到启动入口");
            var order=new java.util.ArrayList<>(names.keySet());
            var collator=java.text.Collator.getInstance(java.util.Locale.CHINA);
            order.sort(java.util.Comparator.comparing((String k)->!saved.contains(k))
                .thenComparing(k->!k.equals("com.tencent.mm")).thenComparing(names::get,collator));
            runOnUiThread(()->{
                if(page!=KEEP || isDestroyed() || currentScroll!=content.getParent())return;
                class Picker {
                    boolean only;
                    int limit=12;
                    void count(){
                        filter.setText(only?"返回全部应用":"只看已保护  ·  "+protectedPackages(prefs).size());
                    }
                    void draw(){
                        list.removeAllViews();count();
                        String q=search.getText().toString().strip().toLowerCase(java.util.Locale.ROOT);
                        var chosen=protectedPackages(prefs);
                        int shown=0;
                        for(String pkg:order){
                            if(only && !chosen.contains(pkg))continue;
                            if(!(names.get(pkg)+" "+pkg).toLowerCase(java.util.Locale.ROOT).contains(q))continue;
                            if(++shown>limit){
                                Button more=rowAction("加载更多应用");
                                more.setOnClickListener(v->{limit+=12;draw();});list.addView(more);break;
                            }
                            LinearLayout card=section(list,null);
                            label(card,names.get(pkg),16);
                            label(card,pkg,14);
                            String[] modes={"仅本体","全部活动"};
                            detailRow(card,"保护范围",modes[ProtectionModule.mainOnly(prefs,pkg)?0:1],()->
                                pick("保护范围 · "+names.get(pkg),modes,ProtectionModule.mainOnly(prefs,pkg)?0:1,idx->{
                                    saveScope(pkg,idx==0).apply();
                                    notifySettings();draw();
                                }));
                            add(card,pkg,ProtectionModule.TASK,"防划卡");
                            add(card,pkg,ProtectionModule.LIVE,"增强保活");
                        }
                        if(shown==0)label(list,only && q.isEmpty()?"暂无受保护的应用":"未找到匹配的应用",14);
                    }
                    SharedPreferences.Editor saveScope(String pkg,boolean main){
                        var edit=prefs.edit().putBoolean("keep_only_"+pkg,main);
                        if(roots.containsKey(pkg))edit.putString("keep_root_"+pkg,String.join(",",roots.get(pkg)));
                        return edit;
                    }
                    void add(LinearLayout card,String pkg,String key,String title){
                        card.addView(CatalogGlass.toggle(SettingsActivity.this,title,ProtectionModule.apps(prefs,key).contains(pkg),on->{
                            var apps=new java.util.TreeSet<>(ProtectionModule.apps(prefs,key));
                            if(on)apps.add(pkg);else apps.remove(pkg);
                            saveScope(pkg,ProtectionModule.mainOnly(prefs,pkg)).putString(key,String.join(",",apps)).apply();
                            notifySettings();count();
                            if(only && !protectedPackages(prefs).contains(pkg))list.post(this::draw);
                        }),new LinearLayout.LayoutParams(-1,-2));
                    }
                }
                Picker picker=new Picker();filter.setEnabled(true);
                filter.setOnClickListener(v->{picker.only=!picker.only;picker.limit=12;picker.draw();});
                search.addTextChangedListener(new android.text.TextWatcher(){
                    public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                    public void onTextChanged(CharSequence s,int a,int b,int c){}
                    public void afterTextChanged(android.text.Editable e){picker.limit=12;picker.draw();}
                });
                picker.draw();
            });
        },"HyperBack-apps").start();
    }

    private void category(LinearLayout content,SharedPreferences prefs){
        String developer=getString(R.string.super_developer_tile),battery="电池保护模式",sleep="装睡模式";
        switch(page){
            case INPUTS -> {
                LinearLayout nav=section(content,"导航手势");
                link(nav,1,"单击、双击和长按小白条");
                if(android.os.Build.VERSION.SDK_INT>=33){
                    link(nav,ORIGINAL_GESTURES,"底角斜滑、扇形菜单与蜂巢");
                    link(nav,THUMB_RANGES,"调整返回和上滑的触发范围");
                }else link(nav,THUMB_PALETTE,"底角快捷动作");
                link(nav,3,"显示与隐藏导航提示条");
                LinearLayout quick=section(content,"便捷操作");
                link(quick,2,"缩放屏幕与分区下滑");
                link(quick,5,"熄屏运行、双击亮屏与定时恢复");
            }
            case WINDOWS -> {
                LinearLayout window=section(content,"窗口管理");
                link(window,CROSS_APP_FREEFORM,"跨应用跳转和小窗位置");
                link(window,SIDEBAR,"全局侧边栏把手");
                link(section(content,"游戏增强"),GAME_FOLLOW_UP,"触控跟手增强与画面比例");
            }
            case ENERGY -> {
                LinearLayout charge=section(content,"充电动画");
                link(charge,4,"选择样式、预览动画与亮屏充电");
                link(charge,REAR_CHARGE,"Alpha、拟态电池与息屏显示");
                addAdvancedToggle(advancedCard(content),ChargingSwitch.ACTION,battery,"开启后充至 80%，使用标准充电。关闭后可充满，使用极速充电。");
            }
            case LAUNCHER -> {
                LinearLayout desktop=section(content,"桌面布局");
                link(desktop,DOCK,"底栏背景、图标和间距");
                link(desktop,RECENTS,"最近任务清理按钮");
            }
            case UI_GROUP -> {
                LinearLayout status=section(content,"状态栏");
                link(status,DUAL_MOBILE_SIGNAL,"双卡信号与流量卡网络制式");
                link(status,SPEED,"上下行速度、刷新间隔和排版");
        String[] tileNames = {developer,battery,sleep,"背屏映射"};
        Class<?>[] tileServices = {DeveloperTile.class,ChargingTile.Protect.class,ScreenHoldTile.class,com.backpad.pad.MappingTile.class};
        int[] tileIcons = {R.drawable.dev_tile,R.drawable.battery_full,R.drawable.screen_hold,R.drawable.backpad_tile};
        detailRow(section(content,null),"添加控制中心磁贴","选择要添加到控制中心的快捷开关",
                () -> GlassDialogs.addTiles(this,tileNames,tileIcons,i -> requestTile(tileServices[i],tileNames[i],tileIcons[i])));
            }
            case KEEP -> keepPage(content,prefs);
            case FRAMEWORK -> {
                int n=protectedPackages(prefs).size();
                link(section(content,"后台管理"),KEEP,n==0?"防划卡与增强保活":"已保护 "+n+" 个应用");
                LinearLayout cast=section(content,"投屏");
                option(cast,prefs,CastScreenKeep.ENABLED,"投屏不熄屏");
                label(cast,"无线投屏时保持手机亮屏，结束后恢复系统息屏时间。手动锁屏不会被唤醒。",14);
                link(section(content,"截屏"),CAPTURE,"组合键秒截图与允许截屏");
                addAdvancedToggle(advancedCard(content),DeveloperSwitch.ACTION,developer,"同步开关开发者选项和 USB 调试。");
            }
        }
    }

    private boolean gestureConfigured() {
        try {return ((HyperBackApp)getApplication()).gesturesEnabled();}
        catch(RuntimeException ignored){return false;}
    }

    private void backupMenu() {
        pick("备份与恢复",new String[]{"导出界面和手势配置","选择备份并预览"},-1,choice->{
            var intent=new android.content.Intent(choice==0?android.content.Intent.ACTION_CREATE_DOCUMENT:
                    android.content.Intent.ACTION_OPEN_DOCUMENT).setType("application/json")
                    .addCategory(android.content.Intent.CATEGORY_OPENABLE);
            if(choice==0) intent.putExtra(android.content.Intent.EXTRA_TITLE,"HyperBack-settings.json");
            try { startActivityForResult(intent,841+choice); }
            catch(RuntimeException e) { reportError("无法打开文件管理器",e); }
        });
    }
    private void transfer(int code,android.net.Uri file) {
        operations.execute(()->{
            try {
                if(code==841) {
                    SettingsFile.export(this,file);
                    runOnUiThread(()->hint("已导出本机界面和手势参数"));
                } else {
                    var changes=SettingsFile.read(this,file);
                    runOnUiThread(()->{
                        if(isFinishing()||isDestroyed()) return;
                        if(changes.isEmpty()){hint("没有可合并的更改");return;}
                        GlassDialogs.confirm(this,"合并 "+changes.size()+" 项配置",SettingsFile.summary(changes),()->{
                            SettingsFile.merge(this,changes);
                            getContentResolver().notifyChange(Config.URI,null);
                            hint("已合并，重启手机后完整加载");render();
                        });
                    });
                }
            } catch(Exception error) { reportError("配置文件处理失败",error); }
        });
    }
}
