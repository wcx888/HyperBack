package dev.hyperback.gestures;
import android.content.*;
import android.graphics.Point;
import android.os.*;
import android.view.*;
import java.lang.reflect.Proxy;
final class PillTouch {
 static void install(Module module, io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam p){
 ClassLoader cl=p.getClassLoader();Class<?> wm=Firmware.type("com.android.server.wm.WindowManagerService",cl);
 module.hook(Firmware.method(wm,"systemReady")).intercept(chain->{Object result=chain.proceed();
 try { observe(module,chain.getThisObject(),cl); }catch(RuntimeException | LinkageError ex){Firmware.log("Pill touch observer: "+ex);}return result;});}
 private static void observe(Module module,Object wm,ClassLoader cl){
 module.cornerWindows.attachWindowManager(wm);
 Context c=(Context)Firmware.field(wm,"mContext"); HandlerThread thread=new HandlerThread("PillTouch");thread.start(); Handler h=new Handler(thread.getLooper());
 Class<?> listener=Firmware.type("android.view.WindowManagerPolicyConstants$PointerEventListener",cl);
 class Touch {volatile int mode; long last; volatile int cornerSide; volatile float cornerScale=1;
 void load(){try{Bundle b=c.getContentResolver().call(Config.URI,"visual",null,null);mode=b!=null&&b.getBoolean("active")?(b.getBoolean("onlyBar")?2:1):0;}catch(RuntimeException e){mode=0;}}
 void event(MotionEvent e){if(mode==0||e.getActionMasked()!=0||!e.isFromSource(InputDevice.SOURCE_TOUCHSCREEN))return;
 Display display=c.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(0);if(display==null)return;
 Point size=new Point();display.getRealSize(size);float density=c.getResources().getDisplayMetrics().density;
 int side = cornerSide;
 float scale = side==0 ? 1 : cornerScale;
 float center = (side==2 ? size.x*(1-scale) : 0)+size.x*scale*.5f;
 boolean bar=Math.abs(e.getRawX()-center)<=55*density*scale && e.getRawY()>=size.y-16*density*scale;
 if(!bar&&(mode==2||e.getEventTime()-last<500))return;last=e.getEventTime();
 h.post(()->c.sendBroadcast(new Intent("dev.hyperback.gestures.TOUCH").setPackage("com.android.systemui").putExtra("bar",bar),"android.permission.STATUS_BAR_SERVICE"));}}
 Touch touch=new Touch();
 c.registerReceiver(new BroadcastReceiver(){
     public void onReceive(Context ctx,Intent i) {
         touch.cornerScale=Math.max(.5f,Math.min(1,i.getFloatExtra("scale",1)));
         touch.cornerSide=i.getIntExtra("side",0);
     }
 },new IntentFilter(Config.CORNER_BOUNDS),"android.permission.STATUS_BAR_SERVICE",h,Context.RECEIVER_EXPORTED);
 c.getContentResolver().registerContentObserver(Config.URI,false,new android.database.ContentObserver(h){public void onChange(boolean self){touch.load();}});
 c.registerReceiver(new BroadcastReceiver(){public void onReceive(Context ctx,Intent i){touch.load();}},new IntentFilter(Intent.ACTION_USER_UNLOCKED),null,h);
 h.post(touch::load);
 Object internal=null;
 java.lang.reflect.Method height=null;
 try {
     internal=Firmware.call(Firmware.type("com.android.server.LocalServices",cl),"getService",
             new Class<?>[]{Class.class},Firmware.type("com.android.server.wm.WindowManagerInternal",cl));
     if (internal!=null) height=Firmware.optional(internal.getClass(),"getInputMethodWindowVisibleHeight",int.class);
 } catch (RuntimeException | LinkageError error) {
     Firmware.log("mBack: IME visibility probe: "+error);
 }
 final Object wmInternal=internal;
 final java.lang.reflect.Method imeHeight=height;
 Object observer=Proxy.newProxyInstance(cl,new Class[]{listener},(obj,m,args)->{switch(m.getName()){
 case "onPointerEvent":
     MotionEvent event=(MotionEvent)args[0];
     module.onThumbPointer(event);
     if(imeHeight!=null) module.onPointer(event,wmInternal,imeHeight);
     touch.event(event);return null;
 case "equals":return obj==args[0];case "hashCode":return System.identityHashCode(obj);default:return "PillTouch";}});
 Firmware.call(wm,"registerPointerEventListener",new Class<?>[]{listener,int.class},observer,0);
 Firmware.log(imeHeight!=null ? "mBack: pointer fallback registered" : "mBack: pointer fallback unavailable (IME visibility)");
 }}
