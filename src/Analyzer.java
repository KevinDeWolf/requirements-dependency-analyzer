import java.io.*;
import java.util.*;
import java.util.regex.*;

public class Analyzer {

    Map<String, Issue> issues = new LinkedHashMap<>();

    //Load CSV

    public void loadCsv(File file) throws IOException {
        BufferedReader br = new BufferedReader(new FileReader(file));

        //first line = column names
        String headerLine = br.readLine();
        if (headerLine == null) {
            br.close();
            throw new IOException("File is empty");
        }
        String[] headers = headerLine.split(",");
        Map<String, Integer> col = new HashMap<>();
        for (int i = 0; i < headers.length; i++)
            col.put(headers[i].trim().toLowerCase(), i);

        String line;
        while ((line = br.readLine()) != null) {
            String[] f = splitLine(line);
            Issue issue  = new Issue();
            issue.key          = cell(f, col, "issue key");
            issue.summary      = cell(f, col, "summary");
            issue.type         = cell(f, col, "issue type").toUpperCase();
            issue.status       = cell(f, col, "status").toUpperCase();
            issue.epicLink     = cell(f, col, "epic link");
            issue.linkedIssues = cell(f, col, "linked issues");
            if (!issue.key.isEmpty())
                issues.put(issue.key, issue);
        }
        br.close();
        System.out.println("Loaded: " + issues.size() + " issues");
    }

    //Find dependencies

    public void findDependencies() {
        Pattern keyRe = Pattern.compile("\\b([A-Z]+-\\d+)\\b");

        for (Issue issue : issues.values()) {

            //epic link column
            if (!issue.epicLink.isEmpty() && issues.containsKey(issue.epicLink))
                issue.deps.add(new String[]{ issue.epicLink, "EPIC CHILD" });

            //linked issues column
            if (issue.linkedIssues.isEmpty()) continue;
            for (String part : issue.linkedIssues.split(",")) {
                Matcher m = keyRe.matcher(part);
                if (!m.find()) continue;
                String target = m.group(1);
                if (!issues.containsKey(target)) continue;

                String lo = part.trim().toLowerCase();
                String type;
                if      (lo.contains("is blocked by")) type = "IS BLOCKED BY";
                else if (lo.contains("blocks"))        type = "BLOCKS";
                else if (lo.contains("implements"))    type = "IMPLEMENTS";
                else if (lo.contains("relates"))       type = "RELATES TO";
                else                                   type = "LINKED";

                issue.deps.add(new String[]{ target, type });
            }
        }

        int total = issues.values().stream().mapToInt(i -> i.deps.size()).sum();
        System.out.println("Dependencies: " + total);
    }

    //Write HTML report

    public void writeReport(File out) throws IOException {
        PrintWriter pw = new PrintWriter(new FileWriter(out));
        pw.println(html());
        pw.close();
        System.out.println("Report: " + out.getAbsolutePath());
    }

    //Helpers

    //get one cell value by column name
    private String cell(String[] fields, Map<String, Integer> col, String name) {
        Integer i = col.get(name);
        return (i != null && i < fields.length) ? fields[i].trim() : "";
    }

    //split CSV linee, handles quoted fields with commas inside
    private String[] splitLine(String line) {
        List<String> parts = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQ = false;
        for (char c : line.toCharArray()) {
            if (c == '"') { inQ = !inQ; }
            else if (c == ',' && !inQ) { parts.add(cur.toString()); cur.setLength(0); }
            else cur.append(c);
        }
        parts.add(cur.toString());
        return parts.toArray(new String[0]);
    }

    //HTML report

    private String html() {
        StringBuilder sb = new StringBuilder();

        //separate epics and stories
        List<Issue> epics   = new ArrayList<>();
        List<Issue> stories = new ArrayList<>();
        for (Issue i : issues.values()) {
            if (i.type.equals("EPIC")) epics.add(i);
            else stories.add(i);
        }

        //dependency lookup: "FROM|TO" -> label, skip epic relationships
        Map<String, String> dm = new HashMap<>();
        for (Issue i : issues.values())
            for (String[] d : i.deps)
                if (!d[1].equals("BELONGS TO EPIC") && !d[1].equals("EPIC CHILD"))
                    dm.put(i.key + "|" + d[0], depLabel(d[1]));

        //group stories under their epic
        Map<String, List<Issue>> groups = new LinkedHashMap<>();
        for (Issue e : epics) groups.put(e.key, new ArrayList<>());
        groups.put("_other", new ArrayList<>());
        for (Issue s : stories) {
            boolean placed = false;
            for (String[] d : s.deps) {
                if ((d[1].equals("BELONGS TO EPIC") || d[1].equals("EPIC CHILD"))
                        && groups.containsKey(d[0])) {
                    groups.get(d[0]).add(s);
                    placed = true; break;
                }
            }
            if (!placed) groups.get("_other").add(s);
        }

        //flat column list
        List<Issue> rows = new ArrayList<>();
        for (List<Issue> g : groups.values()) rows.addAll(g);

        sb.append("<!DOCTYPE html><html><head><meta charset='UTF-8'>")
                .append("<title>Dependency Matrix</title>")
                .append("<style>")
                .append("body{font-family:monospace;margin:20px;font-size:12px}")
                .append("table{border-collapse:collapse}")
                .append("td,th{border:1px solid #999;padding:3px 6px;vertical-align:middle;height:28px;white-space:nowrap;}")
                .append("th{background:#eee}")
                .append(".ep{background:#333;color:#fff}")
                .append("</style></head><body>")
                .append("<h3>Dependency Matrix</h3>");

        //header row
        sb.append("<table><tr><th></th>");
        for (Issue col : rows)
            sb.append("<th>").append(col.key).append("</th>");
        sb.append("</tr>");

        //rows
        for (Map.Entry<String, List<Issue>> entry : groups.entrySet()) {
            if (entry.getValue().isEmpty()) continue;

            //epic header
            String epicLabel = entry.getKey().equals("_other") ? "Other"
                    : entry.getKey() + " — " + issues.get(entry.getKey()).summary;
            sb.append("<tr><td class='ep' colspan='").append(rows.size() + 1)
                    .append("'>").append(epicLabel).append("</td></tr>");

            for (Issue row : entry.getValue()) {
                sb.append("<tr><td><b>").append(row.key).append("</b> ")
                        .append(row.summary).append("</td>");
                for (Issue col : rows) {
                    if (row.key.equals(col.key)) {
                        sb.append("<td>-</td>");
                    } else {
                        String t = dm.get(row.key + "|" + col.key);
                        sb.append("<td>").append(t != null ? t : "").append("</td>");
                    }
                }
                sb.append("</tr>");
            }
        }

        sb.append("</table></body></html>");
        return sb.toString();
    }

    private String depLabel(String t) {
        return switch (t) {
            case "IS BLOCKED BY" -> "blocked by";
            case "BLOCKS"        -> "blocks";
            case "IMPLEMENTS"    -> "implements";
            case "RELATES TO"    -> "relates to";
            default              -> "linked";
        };
    }
}