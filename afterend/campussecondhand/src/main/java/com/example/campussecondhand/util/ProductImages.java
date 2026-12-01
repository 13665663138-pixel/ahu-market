package com.example.campussecondhand.util;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.regex.Pattern;

public final class ProductImages {
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final Pattern SEPARATOR=Pattern.compile(",(?=data:image/|https?://|/)",Pattern.CASE_INSENSITIVE);
    private ProductImages() {}
    public static String first(String images) {
        if(images==null||images.isBlank())return "";
        String value=images.trim();
        if(value.startsWith("[")) {
            try {var array=JSON.readTree(value);if(array.isArray())for(var image:array)if(image.isTextual()&&!image.asText().isBlank())return image.asText();}
            catch(Exception ignored) {return "";}
            return "";
        }
        // Skip the mandatory MIME/header comma before searching for a legacy image separator.
        int start=value.regionMatches(true,0,"data:image/",0,11)?Math.max(0,value.indexOf(',')+1):0;
        var separator=SEPARATOR.matcher(value);
        return separator.find(start)?value.substring(0,separator.start()):value;
    }
}
