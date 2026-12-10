package com.kofhub;

/**
 * Anotacion de resultados en linea. Uno propone quien gano y el otro confirma; solo entonces
 * se apunta en los dos telefonos.
 */
final class Match {
    static final int PROPOSE = 0, ACCEPT = 1, REJECT = 2;

    /** Lo que la pantalla debe hacer. */
    enum Event { NONE, WAIT, ASK, WIN, LOSS, REJECTED, CONFLICT }

    private Boolean mine;     // mi propuesta pendiente: true = gane yo
    private Boolean theirs;   // propuesta del otro, vista desde mi: true = gane yo

    interface Wire {
        void send(int kind, boolean senderWon);
    }

    private final Wire wire;
    int wins, losses;         // de esta sesion

    Match(Wire wire) {
        this.wire = wire;
    }

    private Event record(boolean iWon) {
        mine = theirs = null;
        if (iWon) {
            wins++;
            return Event.WIN;
        }
        losses++;
        return Event.LOSS;
    }

    /** True si la propuesta pendiente del otro dice que gane yo. */
    synchronized boolean peek() {
        return theirs != null && theirs;
    }

    /** Yo digo quien gano. */
    synchronized Event propose(boolean iWon) {
        if (theirs != null) return answer(theirs == iWon);
        if (mine != null) return Event.WAIT;
        mine = iWon;
        wire.send(PROPOSE, iWon);
        return Event.WAIT;
    }

    /** Respondo a la propuesta del otro. */
    synchronized Event answer(boolean yes) {
        if (theirs == null) return Event.NONE;
        boolean iWon = theirs;
        wire.send(yes ? ACCEPT : REJECT, iWon);
        if (yes) return record(iWon);
        theirs = null;
        return Event.NONE;
    }

    /** Llego un mensaje del otro; senderWon esta visto desde el. */
    synchronized Event receive(int kind, boolean senderWon) {
        boolean iWon = !senderWon;
        if (kind == PROPOSE) {
            if (mine == null) {
                theirs = iWon;
                return Event.ASK;
            }
            // Los dos anotaron a la vez: si coinciden vale una sola vez
            if (mine == iWon) return record(iWon);
            mine = null;
            return Event.CONFLICT;
        }
        if (mine == null) return Event.NONE;
        if (kind == ACCEPT && mine == iWon) return record(iWon);
        mine = null;
        return Event.REJECTED;
    }
}
