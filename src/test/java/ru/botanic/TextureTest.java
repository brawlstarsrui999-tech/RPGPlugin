package ru.botanic;

import java.util.*;
import java.util.zip.ZipFile;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.JsonParser;

class TextureTest {
    @Test void everyModelResolvesInsideTwixNamespace() throws IOException {
        String root = "assets/twixrpg/";
        try(var zip = new ZipFile("TwixRPG-1.21.11.zip")) {
            Set<String> sprites = new HashSet<>();
            for(var file:Collections.list(zip.entries())) {
                String path=file.getName();
                assertTrue(path.startsWith(root) || path.equals("pack.mcmeta") || path.equals("pack.png"),path);
                if(!path.startsWith(root+"items/")) continue;
                String id=path.substring((root+"items/").length(),path.length()-5);
                String expected="twixrpg:item/"+id;
                var model=JsonParser.parseString(new String(zip.getInputStream(file).readAllBytes()))
                        .getAsJsonObject().getAsJsonObject("model");
                assertEquals(expected,model.get("model").getAsString());
                var json=zip.getEntry(root+"models/item/"+id+".json");
                assertNotNull(json,id);
                var texture=JsonParser.parseString(new String(zip.getInputStream(json).readAllBytes()))
                        .getAsJsonObject().getAsJsonObject("textures").get("layer0").getAsString();
                assertEquals(expected,texture);
                var png=zip.getEntry(root+"textures/item/"+id+".png");
                assertNotNull(png,id);
                var image=ImageIO.read(zip.getInputStream(png));
                assertEquals(32,image.getWidth());
                assertEquals(32,image.getHeight());
                assertTrue(image.getColorModel().hasAlpha());
                assertTrue(sprites.add(id));
            }
            assertEquals(61,sprites.size());
        }
    }
}
