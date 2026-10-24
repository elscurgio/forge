package forge.gamemodes.career;

import com.thoughtworks.xstream.XStream;
import com.thoughtworks.xstream.security.NoTypePermission;
import com.thoughtworks.xstream.security.NullPermission;
import com.thoughtworks.xstream.security.PrimitiveTypePermission;
import forge.localinstance.properties.ForgeConstants;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Career saves: one gzipped XML file per career, written after every match. Unlike the Gauntlet saves a file that
 * cannot be read is left in place, since it is a whole career.
 */
public final class CareerIO {
    public static final String SUFFIX_DATA = ".dat";

    private CareerIO() {
    }

    public static File getDefaultDir() {
        return new File(ForgeConstants.CAREER_SAVE_DIR);
    }

    private static XStream getSerializer() {
        XStream xStream = new XStream();
        xStream.addPermission(NoTypePermission.NONE);
        xStream.addPermission(NullPermission.NULL);
        xStream.addPermission(PrimitiveTypePermission.PRIMITIVES);
        xStream.allowTypeHierarchy(String.class);
        xStream.allowTypeHierarchy(List.class);
        xStream.allowTypeHierarchy(Map.class);
        xStream.allowTypes(new Class[] {int[].class});
        xStream.allowTypesByWildcard(new String[] {CareerIO.class.getPackage().getName() + ".*"});
        xStream.setMode(XStream.NO_REFERENCES);
        xStream.alias("career", CareerData.class);
        // Careers saved when a win offered a choice of rares: that list now holds the rares received
        xStream.aliasField("rareChoice", CareerData.class, "newRares");
        return xStream;
    }

    public static File getFile(File dir, String careerName) {
        return new File(dir, careerName + SUFFIX_DATA);
    }

    /** Writes to a temporary file first, so a crash mid-save cannot leave a broken career behind. */
    public static void save(File dir, CareerData data) throws IOException {
        Files.createDirectories(dir.toPath());
        File target = getFile(dir, data.getName());
        File temp = new File(dir, data.getName() + SUFFIX_DATA + ".tmp");
        try (Writer out = new OutputStreamWriter(new GZIPOutputStream(new BufferedOutputStream(
                Files.newOutputStream(temp.toPath()))), StandardCharsets.UTF_8)) {
            getSerializer().toXML(data, out);
        }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    public static CareerData load(File file) throws IOException {
        try (Reader in = new InputStreamReader(new GZIPInputStream(Files.newInputStream(file.toPath())), StandardCharsets.UTF_8)) {
            CareerData data = (CareerData) getSerializer().fromXML(in);
            String fileName = file.getName();
            data.setName(fileName.substring(0, fileName.length() - SUFFIX_DATA.length()));
            return data;
        }
    }

    /** Deletes a career's save, and a temporary file a crash mid-save may have left. */
    public static void delete(File dir, String careerName) throws IOException {
        Files.deleteIfExists(getFile(dir, careerName).toPath());
        Files.deleteIfExists(new File(dir, careerName + SUFFIX_DATA + ".tmp").toPath());
    }

    /** The saved careers in a folder, by name. */
    public static List<File> list(File dir) {
        File[] files = dir.listFiles((folder, name) -> name.endsWith(SUFFIX_DATA));
        List<File> careers = new ArrayList<>(files == null ? List.of() : Arrays.asList(files));
        careers.sort(null);
        return careers;
    }
}
