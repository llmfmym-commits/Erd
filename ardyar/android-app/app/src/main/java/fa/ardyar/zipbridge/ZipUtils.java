package fa.ardyar.zipbridge;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Safe ZIP inspection, extraction and packaging helpers. */
public final class ZipUtils {
    private static final int BUFFER_SIZE = 32 * 1024;
    private static final int MAX_ENTRIES = 10_000;
    private static final long MAX_ENTRY_BYTES = 256L * 1024L * 1024L;
    private static final long MAX_TOTAL_BYTES = 1024L * 1024L * 1024L;

    private ZipUtils() {}

    public static final class ImportResult {
        public final int fileCount;
        public final long expandedBytes;
        public ImportResult(int fileCount, long expandedBytes) {
            this.fileCount = fileCount;
            this.expandedBytes = expandedBytes;
        }
    }

    public static String safeFolderName(String value) {
        String cleaned = value == null ? "پروژه" : value.replaceAll("(?i)\\.zip$", "");
        cleaned = cleaned.replaceAll("[^\\p{L}\\p{N}._ -]", "_").trim();
        cleaned = cleaned.replaceAll("\\s+", "_");
        if (cleaned.isEmpty() || cleaned.equals(".") || cleaned.equals("..")) cleaned = "package";
        return cleaned.length() > 70 ? cleaned.substring(0, 70) : cleaned;
    }

    /** Extract one archive under its own folder, rejecting path traversal and oversized archives. */
    public static ImportResult extractArchive(File zipFile, File destinationFolder) throws IOException {
        if (!zipFile.isFile() || zipFile.length() == 0) throw new IOException("فایل ZIP خالی یا نامعتبر است.");
        if (!destinationFolder.exists() && !destinationFolder.mkdirs()) throw new IOException("ساخت پوشهٔ مقصد ممکن نشد.");
        final String root = destinationFolder.getCanonicalPath() + File.separator;
        int files = 0;
        long totalBytes = 0;

        try (ZipFile zip = new ZipFile(zipFile)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            int entryCount = 0;
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (++entryCount > MAX_ENTRIES) throw new IOException("تعداد فایل‌های ZIP بیش از حد مجاز است.");
                String name = entry.getName().replace('\\', '/');
                validateEntryName(name);
                File out = new File(destinationFolder, name);
                String canonical = out.getCanonicalPath();
                if (!canonical.startsWith(root)) throw new IOException("مسیر نامعتبر داخل ZIP شناسایی شد.");

                if (entry.isDirectory()) {
                    if (!out.exists() && !out.mkdirs()) throw new IOException("ساخت پوشه ناموفق بود: " + name);
                    continue;
                }
                long declared = entry.getSize();
                if (declared > MAX_ENTRY_BYTES) throw new IOException("یکی از فایل‌های ZIP بیش از حد بزرگ است.");
                File parent = out.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("ساخت پوشهٔ فایل ناموفق بود.");

                long written = 0;
                try (InputStream in = new BufferedInputStream(zip.getInputStream(entry));
                     FileOutputStream fos = new FileOutputStream(out);
                     BufferedOutputStream output = new BufferedOutputStream(fos)) {
                    byte[] buffer = new byte[BUFFER_SIZE];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        written += n;
                        totalBytes += n;
                        if (written > MAX_ENTRY_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                            throw new IOException("حجم فایل‌های استخراج‌شده از حد مجاز بیشتر است.");
                        }
                        output.write(buffer, 0, n);
                    }
                }
                files++;
            }
        } catch (IOException e) {
            deleteRecursively(destinationFolder);
            throw e;
        }
        return new ImportResult(files, totalBytes);
    }

    private static void validateEntryName(String name) throws IOException {
        if (name.isEmpty() || name.startsWith("/") || name.startsWith("\\\\") || name.matches("^[A-Za-z]:.*")) {
            throw new IOException("ZIP شامل مسیر مطلق و ناامن است.");
        }
        String[] parts = name.split("/");
        for (String part : parts) {
            if (part.equals("..") || part.equals(".")) throw new IOException("ZIP شامل مسیر خروج از پوشه است.");
        }
    }

    public static void createZip(File sourceFolder, File outputZip, String contextText) throws IOException {
        if (!sourceFolder.isDirectory()) throw new IOException("پوشهٔ پروژه پیدا نشد.");
        File outputParent = outputZip.getParentFile();
        if (outputParent != null && !outputParent.exists() && !outputParent.mkdirs()) {
            throw new IOException("ساخت پوشهٔ خروجی ممکن نشد.");
        }
        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(outputZip)))) {
            addFolder(sourceFolder, sourceFolder, zos, outputZip);
            if (contextText != null && !contextText.isEmpty()) {
                zos.putNextEntry(new ZipEntry("ARDYAR_AI_CONTEXT_FA.md"));
                zos.write(contextText.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
    }

    private static void addFolder(File root, File current, ZipOutputStream zos, File outputZip) throws IOException {
        File[] children = current.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.equals(outputZip)) continue;
            if (child.isDirectory()) {
                addFolder(root, child, zos, outputZip);
            } else if (child.isFile()) {
                String relative = root.toURI().relativize(child.toURI()).getPath();
                if (relative.isEmpty()) continue;
                zos.putNextEntry(new ZipEntry(relative));
                try (InputStream in = new BufferedInputStream(new FileInputStream(child))) {
                    byte[] buffer = new byte[BUFFER_SIZE];
                    int n;
                    while ((n = in.read(buffer)) != -1) zos.write(buffer, 0, n);
                }
                zos.closeEntry();
            }
        }
    }

    public static int countFiles(File folder) {
        if (folder == null || !folder.exists()) return 0;
        if (folder.isFile()) return 1;
        int count = 0;
        File[] children = folder.listFiles();
        if (children != null) for (File child : children) count += countFiles(child);
        return count;
    }

    public static long folderSize(File folder) {
        if (folder == null || !folder.exists()) return 0;
        if (folder.isFile()) return folder.length();
        long size = 0;
        File[] children = folder.listFiles();
        if (children != null) for (File child : children) size += folderSize(child);
        return size;
    }

    public static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        // Best effort cleanup; failure leaves the user's other project data untouched.
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
