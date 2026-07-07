package hms;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Very small JSON helper written by hand so the project has zero external
 * dependencies beyond the MySQL driver. It only needs to handle the flat
 * {"key":"value", "key2": 123} request bodies this app sends, and to help
 * build response JSON strings.
 */
public class JsonUtil {

    /** Parses a flat JSON object into a String->String map (numbers come back as their string form too). */
    public static Map<String, String> parseFlatObject(String json) {
        Map<String, String> map = new LinkedHashMap<>();
        if (json == null) return map;
        json = json.trim();
        if (json.startsWith("{")) json = json.substring(1);
        if (json.endsWith("}")) json = json.substring(0, json.length() - 1);

        int i = 0;
        int n = json.length();
        while (i < n) {
            while (i < n && (Character.isWhitespace(json.charAt(i)) || json.charAt(i) == ',')) i++;
            if (i >= n || json.charAt(i) != '"') break;
            i++; // skip opening quote of key
            StringBuilder key = new StringBuilder();
            while (i < n && json.charAt(i) != '"') { key.append(json.charAt(i)); i++; }
            i++; // skip closing quote
            while (i < n && (json.charAt(i) == ':' || Character.isWhitespace(json.charAt(i)))) i++;

            StringBuilder val = new StringBuilder();
            if (i < n && json.charAt(i) == '"') {
                i++;
                while (i < n && json.charAt(i) != '"') {
                    if (json.charAt(i) == '\\' && i + 1 < n) i++;
                    val.append(json.charAt(i));
                    i++;
                }
                i++; // skip closing quote
            } else {
                while (i < n && json.charAt(i) != ',' && json.charAt(i) != '}') { val.append(json.charAt(i)); i++; }
            }
            map.put(key.toString(), val.toString().trim());
        }
        return map;
    }

    public static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }

    public static String str(String key, String value) {
        return "\"" + key + "\":\"" + esc(value) + "\"";
    }

    public static String num(String key, long value) {
        return "\"" + key + "\":" + value;
    }

    public static String obj(String... fields) {
        return "{" + String.join(",", fields) + "}";
    }
}
