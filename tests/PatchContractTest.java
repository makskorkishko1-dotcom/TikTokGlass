// SPDX-License-Identifier: GPL-3.0-only
import app.tiktokglass.patches.PatchContract;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Set;
public class PatchContractTest {
    static void ok(boolean b) { if (!b) throw new AssertionError(); }
    static void reject(Runnable r) { try {r.run(); throw new AssertionError("Accepted invalid value");} catch (IllegalArgumentException expected) {} }
    public static void main(String[] args) throws Exception {
        ok(PatchContract.exactTarget(PatchContract.PACKAGE, PatchContract.VERSION, "2024804020", Set.of(PatchContract.SIGNER)));
        ok(!PatchContract.exactTarget("other", PatchContract.VERSION, "2024804020", Set.of(PatchContract.SIGNER)));
        ok(!PatchContract.exactTarget(PatchContract.PACKAGE, "48.4.3", "2024804020", Set.of(PatchContract.SIGNER)));
        ok(!PatchContract.exactTarget(PatchContract.PACKAGE, PatchContract.VERSION, "2024804021", Set.of(PatchContract.SIGNER)));
        ok(!PatchContract.exactTarget(PatchContract.PACKAGE, PatchContract.VERSION, "2024804020", Set.of()));
        ok(!PatchContract.exactTarget(PatchContract.PACKAGE, PatchContract.VERSION, "2024804020", Set.of(PatchContract.SIGNER,"other")));
        String words = "  hello # : = ! \\GGSEL\nМУСОР\n😀";
        String creators = "@abc\nfilterEnabled=true";
        byte[] raw = PatchContract.settings(true,72,100,100,false,false,words,creators);
        Properties p = new Properties();
        p.load(new StringReader(new String(raw, StandardCharsets.UTF_8)));
        ok(p.size()==8 && p.getProperty("blockedWords").equals(words) && p.getProperty("blockedCreators").equals(creators));
        ok(p.getProperty("filterEnabled").equals("false"));
        reject(() -> PatchContract.settings(true,19,100,100,false,false,"",""));
        reject(() -> PatchContract.settings(true,72,126,100,false,false,"",""));
        reject(() -> PatchContract.settings(true,72,100,74,false,false,"",""));
        reject(() -> PatchContract.settings(true,72,100,100,false,false,"a".repeat(2049),""));
        reject(() -> PatchContract.settings(true,72,100,100,false,false,"漢".repeat(2048),"字".repeat(2048)));
        reject(() -> PatchContract.settings(true,72,100,100,false,false,"\u202e",""));
        reject(() -> PatchContract.settings(true,72,100,100,false,false,"\ud800",""));
        ok(PatchContract.activityRegister(2)==0 && PatchContract.activityRegister(300)==298);
        reject(() -> PatchContract.activityRegister(1));
        for (int count=2; count<300; count++) {
            int receiver=count-2;
            for (int dest=0; dest<count; dest++) {
                ok(PatchContract.preservesReceiver(count,receiver,dest,false)==(dest!=receiver));
                ok(PatchContract.preservesReceiver(count,receiver,dest,true)==
                    (dest+1<count && dest!=receiver && dest+1!=receiver));
            }
        }
        ok(!PatchContract.preservesReceiver(3,0,1,false));
        ok(!PatchContract.preservesReceiver(3,1,-1,false));
        ok(!PatchContract.preservesReceiver(3,1,3,false));
        ok(PatchContract.returnRegister(300,255)==255);
        reject(() -> PatchContract.returnRegister(300,256));
        reject(() -> PatchContract.returnRegister(1,1));
        System.out.println("PatchContract exact target, properties injection/Unicode/size/range, and register bounds PASS");
    }
}
