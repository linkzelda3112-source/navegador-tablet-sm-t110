package javax.microedition.midlet;

import com.j2meplay.rt.RuntimeEnv;
import javax.microedition.lcdui.Display;

public abstract class MIDlet {
    protected MIDlet() {}

    protected abstract void startApp() throws MIDletStateChangeException;
    protected abstract void pauseApp();
    protected abstract void destroyApp(boolean unconditional) throws MIDletStateChangeException;

    public final void notifyDestroyed() { Display.exitRequested(); }
    public final void notifyPaused() {}
    public final void resumeRequest() {}

    public final String getAppProperty(String key) { return RuntimeEnv.appProps.get(key); }

    public final boolean platformRequest(String url) throws javax.microedition.io.ConnectionNotFoundException {
        return Display.platformRequest(url);
    }

    public final int checkPermission(String permission) { return 1; }

    // acceso del motor (los metodos reales son protected)
    public final void engineStart() throws MIDletStateChangeException { startApp(); }
    public final void enginePause() { pauseApp(); }
    public final void engineDestroy() throws MIDletStateChangeException { destroyApp(true); }
}
