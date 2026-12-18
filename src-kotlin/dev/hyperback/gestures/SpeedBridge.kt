package dev.hyperback.gestures
import java.lang.reflect.Executable
import android.view.View
internal fun loadClassOrNull(name:String,loader:ClassLoader)=runCatching{loader.loadClass(name)}.getOrNull()
internal fun Any?.getObjectField(name:String)=runCatching{Firmware.field(this,name)}.getOrNull()
internal fun dp2px(view:View,v:Float) = Math.round(v*view.resources.displayMetrics.density)
internal fun logSpeed(vararg parts:Any?)=Firmware.log(parts.joinToString())
internal fun List<Executable>.createAfterHooks(fn:(HookParam)->Unit)=forEach {
    BaseHook.installHook(it,object:IMethodHook { override fun after(param:HookParam)=fn(param) })
}
internal fun List<Executable>.createBeforeHooks(fn:(HookParam)->Unit)=forEach { it.createBeforeHook(fn) }
internal fun Executable.createBeforeHook(fn:(HookParam)->Unit)=BaseHook.installHook(this, object:IMethodHook {
    override fun before(param:HookParam)=fn(param)
})
