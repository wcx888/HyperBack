package android.view;

import android.os.Looper;

// Compile-time declaration. Android supplies the runtime class.
public abstract class InputEventReceiver {
    public InputEventReceiver(InputChannel channel, Looper looper) {}
    public abstract void onInputEvent(InputEvent event);
    public final void finishInputEvent(InputEvent event, boolean handled) {}
}
