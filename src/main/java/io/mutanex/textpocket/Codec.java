package io.mutanex.textpocket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class Codec {
    private Codec() {}
    public static final int LIMIT = 1_000_000;
    public static final String[] FORMATS = {"TXT — исходный текст", "Markdown — .md", "JSON — текст в объекте", "JSON — форматировать", "JSONL — текст по строкам", "HTML — текст в документе", "CSV — строки в колонке", "Base64 — UTF-8", "Свой формат / расширение"};
    public static final String[] EXT = {"txt","md","json","json","jsonl","html","csv","txt","txt"};
    public static final String[] MIME = {"text/plain","text/markdown","application/json","application/json","application/x-ndjson","text/html","text/csv","text/plain","application/octet-stream"};
    public static String convert(String input, int format) {
        if (input.length() > LIMIT) throw new IllegalArgumentException("Лимит: 1 000 000 символов UTF-16");
        switch(format) {
            case 0: case 1: case 8: return input;
            case 2: return "{\n  \"text\": " + quote(input) + "\n}\n";
            case 3: return new Json(input).pretty();
            case 4: {
                StringBuilder out = new StringBuilder(input.length()+32);
                for(String line:input.split("\\r\\n|\\r|\\n",-1)) out.append("{\"text\":").append(quote(line)).append("}\n");
                return out.toString();
            }
            case 5: return "<!doctype html>\n<html lang=\"ru\"><meta charset=\"utf-8\"><title>TextPocket</title><body><pre>"+ input.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;") +"</pre></body></html>\n";
            case 6: {
                StringBuilder out=new StringBuilder("text\r\n");
                for(String line:input.split("\\r\\n|\\r|\\n",-1)) {
                    String stripped=line.trim();
                    if(!stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0))>=0) line="'"+line;
                    out.append('"').append(line.replace("\"","\"\"")).append("\"\r\n");
                }
                return out.toString();
            }
            case 7: return Base64.getEncoder().encodeToString(input.getBytes(StandardCharsets.UTF_8));
            default: throw new IllegalArgumentException("Неизвестный формат");
        }
    }
    static String quote(String s) {
        StringBuilder b=new StringBuilder(s.length()+2).append('"');
        for(int i=0;i<s.length();i++) {
            char c=s.charAt(i);
            switch(c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\b': b.append("\\b"); break;
                case '\f': b.append("\\f"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if(c<32 || (Character.isSurrogate(c) && !(Character.isHighSurrogate(c)&&i+1<s.length()&&Character.isLowSurrogate(s.charAt(i+1))) && !(Character.isLowSurrogate(c)&&i>0&&Character.isHighSurrogate(s.charAt(i-1))))) {
                        b.append("\\u"); for(int shift=12;shift>=0;shift-=4) b.append("0123456789abcdef".charAt((c>>shift)&15));
                    } else b.append(c);
            }
        }
        return b.append('"').toString();
    }
    private static final class Json {
        final String s; int p; final StringBuilder out;
        Json(String s){this.s=s;out=new StringBuilder(s.length()+32);}
        String pretty(){ws();val(0);ws();if(p!=s.length())bad();return out.append('\n').toString();}
        void bad(){throw new IllegalArgumentException("Некорректный JSON, позиция "+(p+1));}
        void ws(){while(p<s.length()&&" \t\r\n".indexOf(s.charAt(p))>=0)p++;}
        char peek(){ws();return p<s.length()?s.charAt(p):0;}
        boolean take(char c){if(peek()==c){p++;return true;}return false;}
        void line(int n){out.append('\n');for(int i=0;i<n;i++)out.append("  ");if(out.length()>8_000_000)throw new IllegalArgumentException("Слишком большой результат JSON");}
        void val(int d){
            if(d>128)throw new IllegalArgumentException("JSON вложен глубже 128 уровней");
            char c=peek();
            if(c=='{'||c=='['){
                p++;out.append(c);char end=c=='{'?'}':']';
                if(take(end)){out.append(end);return;}
                do{
                    line(d+1);
                    if(c=='{'){str();if(!take(':'))bad();out.append(": ");}
                    val(d+1);
                    if(!take(','))break;out.append(',');
                }while(true);
                if(!take(end))bad();line(d);out.append(end);
            }else if(c=='"')str();
            else if(c=='t')lit("true");else if(c=='f')lit("false");else if(c=='n')lit("null");
            else num();
        }
        void lit(String token){if(!s.startsWith(token,p))bad();out.append(token);p+=token.length();}
        void str(){
            ws();int start=p;if(p>=s.length()||s.charAt(p++)!='"')bad();
            while(p<s.length()){
                char c=s.charAt(p++);if(c=='"'){out.append(s,start,p);return;}if(c<32)bad();
                if(c=='\\'){
                    if(p>=s.length())bad();char e=s.charAt(p++);
                    if(e=='u'){for(int i=0;i<4;i++){if(p>=s.length()||"0123456789abcdefABCDEF".indexOf(s.charAt(p++))<0)bad();}}
                    else if("\"\\/bfnrt".indexOf(e)<0)bad();
                }
            }bad();
        }
        boolean digit(){return p<s.length()&&s.charAt(p)>='0'&&s.charAt(p)<='9';}
        void num(){
            int start=p;if(p<s.length()&&s.charAt(p)=='-')p++;
            if(!digit())bad();if(s.charAt(p)=='0')p++;else while(digit())p++;
            if(p<s.length()&&s.charAt(p)=='.'){p++;if(!digit())bad();while(digit())p++;}
            if(p<s.length()&&(s.charAt(p)=='e'||s.charAt(p)=='E')){
                p++;if(p<s.length()&&(s.charAt(p)=='+'||s.charAt(p)=='-'))p++;
                if(!digit())bad();while(digit())p++;
            }out.append(s,start,p);
        }
    }
}
