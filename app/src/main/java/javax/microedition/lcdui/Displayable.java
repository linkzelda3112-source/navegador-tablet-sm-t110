package javax.microedition.lcdui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public abstract class Displayable {
    private String title;
    private Ticker ticker;
    private final ArrayList<Command> commands = new ArrayList<Command>();
    private CommandListener listener;
    /** Se incrementa cada vez que cambian comandos/título, para que la UI se refresque. */
    volatile int uiVersion;

    public String getTitle() { return title; }
    public void setTitle(String s) { title = s; uiVersion++; Display.notifyChanged(this); }
    public Ticker getTicker() { return ticker; }
    public void setTicker(Ticker t) { ticker = t; uiVersion++; Display.notifyChanged(this); }

    public void addCommand(Command cmd) {
        if (cmd == null) throw new NullPointerException();
        synchronized (commands) { if (!commands.contains(cmd)) commands.add(cmd); }
        uiVersion++; Display.notifyChanged(this);
    }
    public void removeCommand(Command cmd) {
        synchronized (commands) { commands.remove(cmd); }
        uiVersion++; Display.notifyChanged(this);
    }
    public void setCommandListener(CommandListener l) { listener = l; }
    public CommandListener getCommandListener() { return listener; }

    /** Comandos ordenados por prioridad (menor número = más importante). */
    public List<Command> getCommandList() {
        ArrayList<Command> copy;
        synchronized (commands) { copy = new ArrayList<Command>(commands); }
        Collections.sort(copy, new Comparator<Command>() {
            public int compare(Command a, Command b) { return a.getPriority() - b.getPriority(); }
        });
        return copy;
    }

    /** Llama al listener en el hilo de eventos del juego. */
    public void fireCommand(final Command c) {
        final CommandListener l = listener;
        if (l == null) return;
        final Displayable self = this;
        EventQueue.post(new Runnable() { public void run() { l.commandAction(c, self); } });
    }

    public boolean isShown() { return Display.getCurrentDisplayable() == this; }
    public int getWidth() { return Display.screenWidth; }
    public int getHeight() { return Display.screenHeight; }
    protected void sizeChanged(int w, int h) {}
    void showNotify() {}
    void hideNotify() {}
}
