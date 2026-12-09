import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class Main {
    static boolean contains(byte[] hay, String needle) {
        byte[] n = needle.getBytes();
        outer:
        for (int i = 0; i + n.length <= hay.length; i++) {
            for (int j = 0; j < n.length; j++) {
                if (hay[i + j] != n[j]) continue outer;
            }
            return true;
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        File src = new File("/storage/emulated/0/Android/data/com.tyron.code/files/codeassist/projects/shubh/cli-agents/build/outputs/apk/debug/cli-agents-debug.apk");
        File dst = new File("/storage/emulated/0/Download/cli-agents-debug.apk");
        long total = 0;
        try (InputStream is = new FileInputStream(src); OutputStream os = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int r;
            while ((r = is.read(buf)) > 0) {
                os.write(buf, 0, r);
                total += r;
            }
        }
        System.out.println("copied " + total + " bytes (source " + src.length() + ")");

        String[] needles = {"Chat history", "session/resume", "Old Gemini CLI install", "Copy whole chat", "Explain the file", "gemini --experimental-acp", "@google/gemini-cli"};
        boolean[] found = new boolean[needles.length];
        try (ZipFile z = new ZipFile(dst)) {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".dex")) continue;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                try (InputStream is = z.getInputStream(e)) {
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = is.read(buf)) > 0) bos.write(buf, 0, r);
                }
                byte[] data = bos.toByteArray();
                for (int i = 0; i < needles.length; i++) if (contains(data, needles[i])) found[i] = true;
            }
        }
        for (int i = 0; i < needles.length; i++) System.out.println(needles[i] + " = " + found[i]);
    }
}
