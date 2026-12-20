package dev.hyperback.gestures;

import android.content.Context;
import android.content.Intent;
import android.os.BatteryManager;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;

// HyperOS 4 MiuiChargeManager / ChargeUtils / MiuiChargeTurboView.
final class ChargeReadout {
    static final String ACTION="miui.intent.action.ACTION_QUICK_CHARGE_TYPE";
    private int type,watts,verified=-1,plug,status;
    String text="";
    int color;
    static int level(Intent i,int previous){
        int value=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
        return value>=0 && value<=100 ? value : previous;
    }
    void reset(){ type=watts=plug=status=0;verified=-1;text=""; }
    void power(Context c,Intent i){
        type=i.getIntExtra("miui.intent.extra.quick_charge_type",-1);
        watts=i.getIntExtra("miui.intent.extra.POWER_MAX",-1);
        verified=i.getIntExtra("miui.intent.extra.PD_VERIFIED",-1);
        refresh(c);
    }
    void battery(Context c,Intent i){
        plug=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0);
        status=i.getIntExtra(BatteryManager.EXTRA_STATUS,1);
        if(plug==0){reset();return;}
        refresh(c);
    }
    void refresh(Context c){
        boolean closed=false;
        if(type==4 && plug!=4 && plug!=0){
            try {
                boolean dual=Boolean.TRUE.equals(Firmware.call(Firmware.type("android.os.SystemProperties",null),
                    "getBoolean",new Class<?>[]{String.class,boolean.class},"persist.vendor.accelerate.charge",false));
                closed=dual && (verified==0 || Settings.Secure.getInt(c.getContentResolver(),"key_fast_charge_enabled",0)==0);
            } catch(RuntimeException | LinkageError ignored){closed=true;}
        }
        format(plug,status,type,watts,closed);
    }
    void format(int source,int state,int speed,int power,boolean closed){
        text="";color=0xffffffff;
        if((source!=1 && source!=2 && source!=4)||(state!=2 && state!=4 && state!=5))return;
        if(speed==1){text="快速充电";color=0x8cffffff;}
        else if(speed==2 || speed==3){text="Mi TURBO CHARGE";}
        else if(speed==4 && power>0){
            text=power+(closed?"W":"W MAX");
            color=closed?0x99ffffff:0xffffcc00;
        }
    }
    static ChargeReadout demo(){
        ChargeReadout demo=new ChargeReadout();
        demo.format(1,2,4,90,false);
        return demo;
    }
    CharSequence label(int level){
        String number=level+"%";
        if(text.isEmpty())return number;
        SpannableString label=new SpannableString(number+"\n"+text);
        label.setSpan(new RelativeSizeSpan(.43f),number.length()+1,label.length(),33);
        label.setSpan(new ForegroundColorSpan(color),number.length()+1,label.length(),33);
        return label;
    }
}
