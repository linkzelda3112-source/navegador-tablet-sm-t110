import com.outbreakhub.DiscCheck;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.channels.FileChannel;

/** Prueba DiscCheck con un ISO sintético mínimo. */
public class DiscCheckTest {
    public static void main(String[] args) throws Exception {
        byte[] iso = new byte[20 * 2048];
        ByteBuffer b = ByteBuffer.wrap(iso).order(ByteOrder.LITTLE_ENDIAN);
        int pvd = 16 * 2048;
        System.arraycopy("CD001".getBytes(), 0, iso, pvd + 1, 5);
        b.putInt(pvd + 158, 17).putInt(pvd + 166, 2048);
        byte[] cnf = "BOOT2 = cdrom0:\\SLUS_207.65;1\r\nVER = 2.00\r\n".getBytes();
        int dir = 17 * 2048;
        byte[] name = "SYSTEM.CNF;1".getBytes();
        iso[dir] = 46;
        b.putInt(dir + 2, 18).putInt(dir + 10, cnf.length);
        iso[dir + 32] = (byte) name.length;
        System.arraycopy(name, 0, iso, dir + 33, name.length);
        System.arraycopy(cnf, 0, iso, 18 * 2048, cnf.length);
        Path p = Files.createTempFile("disc", ".iso");
        Files.write(p, iso);
        try (FileChannel ch = FileChannel.open(p)) {
            DiscCheck.Disc d = DiscCheck.read(ch);
            if (!d.serial.equals(DiscCheck.FILE1) || !d.version.equals("2.00"))
                throw new AssertionError(d.serial + " " + d.version);
        }
        Files.delete(p);
        System.out.println("OK");
    }
}
