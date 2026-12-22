package io.darkman.flash;
import java.io.IOException;
import java.util.regex.*;
final class Filesafe {
    static String name(String raw)throws IOException{
        String base=raw.trim().replaceFirst("(?i)\\.bin$","").replaceAll("\\s+","_");
        Firmware.check(base.matches("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,119}")&&!base.contains("..")
            &&!base.matches("(?i)(con|prn|aux|nul|com[0-9]|lpt[0-9])(\\..*)?"),"Use 1–120 letters, digits, underscores, dots or hyphens");
        return base+".bin";
    }
    static String originalMac(String name){
        Matcher m=Pattern.compile("_([A-F0-9]{12})_").matcher(name);
        return m.find()?m.group(1):"MAC-unavailable";
    }
}
