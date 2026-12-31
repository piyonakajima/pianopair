package jp.piyonakajima.pianopair;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import jp.piyonakajima.pianopair.MidiFiles.Event;

public final class ScoreTest {
    private static Event event(long us, int status, int key, int value) {
        return new Event(us, new byte[]{(byte) status, (byte) key, (byte) value});
    }

    private static void check(boolean valid, String reason) {
        if (!valid) throw new AssertionError(reason);
    }

    private static String value(Element parent, String tag) {
        return parent.getElementsByTagName(tag).item(0).getTextContent();
    }

    private static Document verify(byte[] xml, int bars) throws Exception {
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml));
        NodeList measures = doc.getElementsByTagName("measure");
        check(measures.getLength() == bars, "measure count");
        for (int i = 0; i < bars; i++) {
            Element bar = (Element) measures.item(i);
            check(bar.getElementsByTagName("backup").getLength() == 1, "backup count");
            Element backup = (Element) bar.getElementsByTagName("backup").item(0);
            check(value(backup, "duration").equals("16"), "backup length");
            int[] totals = new int[3];
            NodeList notes = bar.getElementsByTagName("note");
            for (int j = 0; j < notes.getLength(); j++) {
                Element n = (Element) notes.item(j);
                if (n.getElementsByTagName("chord").getLength() == 0) {
                    int staff = Integer.parseInt(value(n, "staff"));
                    totals[staff] += Integer.parseInt(value(n, "duration"));
                }
            }
            check(totals[1] == 16 && totals[2] == 16, "incomplete measure");
        }
        return doc;
    }

    public static void main(String[] args) throws Exception {
        // One inverted major triad with a held bass across the bar line.
        List<Event> source = Arrays.asList(event(2300000, 0x80, 52, 32),
                event(125000, 0x90, 52, 80), event(126000, 0x91, 60, 90),
                event(127000, 0x91, 67, 70), event(500000, 0x91, 60, 0),
                event(625000, 0xb1, 123, 0));
        byte[] xml = Score.musicXml(Collections.unmodifiableList(source), 120);
        Document doc = verify(xml, 2);
        Element h = (Element) doc.getElementsByTagName("harmony").item(0);
        check(value(h, "root-step").equals("C") && value(h, "kind").equals("major")
                && value(h, "bass-step").equals("E") && value(h, "offset").equals("1"),
                "inversion or offset");
        check(doc.getElementsByTagName("chord").getLength() == 1, "simultaneous note group");
        check(doc.getElementsByTagName("tie").getLength() >= 2, "held note");
        check(doc.getElementsByTagName("tied").getLength() == doc.getElementsByTagName("tie")
                .getLength(), "ties for playback and display");
        check(source.get(0).us == 2300000 && source.get(2).data[2] == 90, "input changed");

        Document empty = verify(Score.musicXml(Collections.emptyList(), Double.NaN), 1);
        check(empty.getElementsByTagName("rest").getLength() == 2, "whole-measure rests");
        check(empty.getElementsByTagName("harmony").getLength() == 0, "invented harmony");
        List<Event> layered = Arrays.asList(event(0, 0x91, 60, 80), event(1, 0x92, 60, 80),
                event(250000, 0x81, 60, 0), event(500000, 0x82, 60, 0));
        Document unison = verify(Score.musicXml(layered, 120), 1);
        Element first = (Element) unison.getElementsByTagName("note").item(0);
        check(unison.getElementsByTagName("pitch").getLength() == 1
                && value(first, "staff").equals("1") && value(first, "duration").equals("4"),
                "layered unison at middle C");
        verify(Score.musicXml(Arrays.asList(event(0, 0x90, 59, 90),
                event(500000, 0x90, 59, 90)), 96), 1);
        if (args.length == 1 && args[0].equals("--xml")) System.out.write(xml);
        else System.out.println("ScoreTest passed");
    }
}
