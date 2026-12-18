package dev.hyperback.gestures;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

public final class ShortcutLaunchActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int action = getIntent().getIntExtra("action",0);
        String target = getIntent().getStringExtra("target");
        boolean freeform = getIntent().getBooleanExtra("freeform",false);
        if (!ShortcutActions.launch(this,action,target == null ? "" : target,freeform)) {
            Diagnostics.record(this,"无法打开快捷入口 · 动作 "+action);
            Toast.makeText(this,freeform ? "无法以小窗打开此应用" : "无法打开快捷入口，请检查应用或链接",Toast.LENGTH_SHORT).show();
        } else {
            Diagnostics.record(this,"已交给系统打开快捷入口 · 动作 "+action);
        }
        finish();
    }

    static Intent intent(int action,String target,boolean freeform) {
        return new Intent().setClassName(ShortcutLaunchActivity.class.getPackageName(),ShortcutLaunchActivity.class.getName())
                .putExtra("action",action).putExtra("target",target).putExtra("freeform",freeform)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
    }
}
