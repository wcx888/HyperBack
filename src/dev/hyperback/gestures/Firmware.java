package dev.hyperback.gestures;

import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Cached, exact signatures for firmware methods and fields used by the module. */
final class Firmware {
    private record Signature(Class<?> owner, String name, List<Class<?>> parameters) {}
    private static final Map<Signature,Method> methods = new ConcurrentHashMap<>();
    private static final Map<Signature,Field> fields = new ConcurrentHashMap<>();
    static Class<?> type(String name, ClassLoader loader) {
        try { return Class.forName(name,false,loader); }
        catch (ClassNotFoundException e) { throw new IllegalStateException(name,e); }
    }
    static Method optional(Class<?> owner,String name,Class<?>... args) {
        Signature key = new Signature(owner,name,Arrays.asList(args));
        return methods.computeIfAbsent(key, ignored -> {
            for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
                try {
                    Method m = c.getDeclaredMethod(name,args);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException absent) { }
            }
            return null;
        });
    }
    static Method method(Class<?> owner,String name,Class<?>... args) {
        Method m = optional(owner,name,args);
        if (m == null) throw new IllegalStateException(owner.getName()+"."+name);
        return m;
    }
    static Object field(Object obj,String name) {
        Signature key = new Signature(obj.getClass(),name,Collections.emptyList());
        Field field = fields.computeIfAbsent(key, ignored -> {
            for (Class<?> c = obj.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    return f;
                } catch (NoSuchFieldException absent) { }
            }
            throw new IllegalStateException(name);
        });
        try { return field.get(obj); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }
    static Object call(Object receiver,String name) { return call(receiver,name,new Class<?>[0]); }
    static Object call(Object receiver,String name,Class<?>[] types,Object... args) {
        boolean isStatic = receiver instanceof Class<?>;
        Method m = method(isStatic ? (Class<?>)receiver : receiver.getClass(),name,types);
        try { return m.invoke(isStatic ? null : receiver,args); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(name,e); }
    }
    static java.util.function.Consumer<String> logger = message -> android.util.Log.i("HyperBack",message);
    static void log(String message) { logger.accept(message); }
}
