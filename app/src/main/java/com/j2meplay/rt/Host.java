package com.j2meplay.rt;

import javax.microedition.lcdui.Displayable;

/** Puente entre el motor MIDP y la actividad de Android. Se puede llamar desde cualquier hilo. */
public interface Host {
    /** Cambió la pantalla actual (Canvas, Form, List, Alert...). */
    void showDisplayable(Displayable d);
    /** Hay un cuadro nuevo en el búfer de pantalla. */
    void frameReady();
    /** Cambió título o comandos del Displayable actual. */
    void displayableChanged(Displayable d);
    void vibrate(int ms);
    /** El MIDlet llamó notifyDestroyed(). */
    void exit();
    boolean platformRequest(String url);
    void setFullScreen(boolean full);
}
