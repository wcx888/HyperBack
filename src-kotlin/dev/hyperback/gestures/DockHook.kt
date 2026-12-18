package dev.hyperback.gestures
import java.lang.reflect.Executable
abstract class DockHook {
    protected val TAG="HyperBack.Dock"
    abstract fun init()
    protected fun registerHotReloadCleanup(cleanup:()->Unit) { /* Process lifetime */ }
    internal fun Executable.createBeforeHook(fn:(HookParam)->Unit) = dockHook(this,true,fn)
    internal fun Executable.createAfterHook(fn:(HookParam)->Unit) = dockHook(this,false,fn)
}
internal fun dockHook(method:Executable,before:Boolean,fn:(HookParam)->Unit) =
    DockBridge.module.hook(method).intercept { chain ->
        val p=HookParam(chain.thisObject,chain.args.toTypedArray())
        if(before){
            try { fn(p) } catch(e:Throwable){ Firmware.log("Dock before $e");return@intercept chain.proceed() }
            if(p.isSkipped) return@intercept p.result
        }
        val value=chain.proceed()
        if(!before){
            p.result=value
            // The upstream onTransact after-hook consumes its own reply by returning true.
            try { fn(p); return@intercept p.result } catch(e:Throwable){ Firmware.log("Dock after $e") }
        }
        value
    }
internal fun Executable.createAfterHook(fn:(HookParam)->Unit)=dockHook(this,false,fn)
internal fun loadClass(name:String):Class<*> = Class.forName(name,false,DockBridge.loader)
internal fun <T> Any.getObjectFieldAs(name:String):T = Firmware.field(this,name) as T
internal fun Any.callMethod(name:String,vararg args:Any?):Any? = DockBridge.invoke(javaClass,this,name,*args)
