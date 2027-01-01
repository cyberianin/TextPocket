package io.mutanex.textpocket;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class CodecTest {
    static int checks;
    static void eq(String a,String b){checks++;if(!a.equals(b))throw new AssertionError("Mismatch: "+a.substring(0,Math.min(80,a.length())));}
    static void reject(String text){checks++;try{Codec.convert(text,3);}catch(IllegalArgumentException ex){return;}throw new AssertionError("Accepted invalid JSON "+text);}
    public static void main(String[] args) {
        String s="Привет 👋\n# Markdown\n```rust\nfn main() {}\n```\t\"\\\r";
        eq(Codec.convert(s,0),s);eq(Codec.convert(s,1),s);eq(Codec.convert(s,8),s);
        eq(Codec.convert("a\"\n\\",2),"{\n  \"text\": \"a\\\"\\n\\\\\"\n}\n");
        eq(Codec.convert("{\"x\": [1,true,null, {\"n\":-0.123e-200}],\"big\":9999999999999999999999999999999}",3),"{\n  \"x\": [\n    1,\n    true,\n    null,\n    {\n      \"n\": -0.123e-200\n    }\n  ],\n  \"big\": 9999999999999999999999999999999\n}\n");
        eq(Codec.convert("a\r\nб\n",4),"{\"text\":\"a\"}\n{\"text\":\"б\"}\n{\"text\":\"\"}\n");
        eq(Codec.convert("a\"b\n=cmd",6),"text\r\n\"a\"\"b\"\r\n\"'=cmd\"\r\n");
        eq(new String(Base64.getDecoder().decode(Codec.convert(s,7)), StandardCharsets.UTF_8),s);
        if(!Codec.convert("<script>&",5).contains("&lt;script&gt;&amp;"))throw new AssertionError();
        for(String bad:new String[]{"","[1,]","{a:1}","{\"a\":}","01","[1 2]","1.","1e","NaN","true false","\"\\x\"","\"\\u111x\"","[".repeat(130)+"0"+"]".repeat(130)})reject(bad);
        for(int size:new int[]{10000,100000,1000000}){
            String large=("aБ\n".repeat(size/3+1)).substring(0,size);
            long start=System.nanoTime();
            for(int f:new int[]{0,1,2,4,5,6,7,8}){
                String result=Codec.convert(large,f);if(result.isEmpty())throw new AssertionError();checks++;
            }
            eq(Codec.convert(large,0),large);eq(Codec.convert(large,1),large);
            System.out.printf("size=%d all 8 conversions %.1f ms%n",size,(System.nanoTime()-start)/1e6);
        }
        try{Codec.convert("x".repeat(1_000_001),0);throw new AssertionError();}catch(IllegalArgumentException e){checks++;}
        System.out.println("PASS "+checks+" checks");
    }
}
