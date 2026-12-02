package com.j2meplay.rt;

import java.io.File;
import java.io.PrintStream;
import java.io.ByteArrayOutputStream;

/** Convierte un .jar de J2ME (bytecode Java) en un .jar con classes.dex que Android puede cargar. */
public final class Converter {
    private Converter() {}

    /** Devuelve null si todo salio bien, o un mensaje de error. Se debe llamar en un proceso desechable. */
    public static String convert(File inJar, File outJar) {
        PrintStream oldOut = System.out, oldErr = System.err;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream cap = new PrintStream(captured);
        try {
            if (outJar.exists()) { outJar.setWritable(true); outJar.delete(); }
            System.setOut(cap);
            System.setErr(cap);
            File patched = new File(outJar.getAbsolutePath() + ".patched.jar");
            File src = inJar;
            try {
                int n = ClassPatcher.patchJar(inJar, patched);
                GameLog.info("Parche de recursos: " + n + " llamadas");
                src = patched;
            } catch (Throwable t) {
                GameLog.info("No se pudo parchear el jar: " + t);
            }
            String[] args = {
                    "--no-strict",
                    "--output=" + outJar.getAbsolutePath(),
                    src.getAbsolutePath()
            };
            com.android.dx.command.dexer.Main.main(args);
            patched.delete();
        } catch (Throwable t) {
            return "dx fallo: " + t + "\n" + captured.toString();
        } finally {
            cap.flush();
            System.setOut(oldOut);
            System.setErr(oldErr);
        }
        if (!outJar.exists() || outJar.length() == 0) {
            return "dx no genero salida.\n" + captured.toString();
        }
        String log = captured.toString().trim();
        if (log.length() > 0) GameLog.info("dx: " + log);
        return null;
    }
}
