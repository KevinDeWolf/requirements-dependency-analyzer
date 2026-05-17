import java.io.File;

public class Main {

    public static void main(String[] args) {
        if (args.length < 1) {
            System.out.println("Usage: Main <jira_export.csv> [output.html]");
            return;
        }

        File csv = new File(args[0]);
        if (!csv.exists()) {
            System.out.println("File not found: " + args[0]);
            return;
        }
        File out = args.length >= 2 ? new File(args[1]) : new File("dependency_report.html");

        try {
            Analyzer analyzer = new Analyzer();
            analyzer.loadCsv(csv);
            analyzer.findDependencies();
            analyzer.writeReport(out);

            // open the report in the default browser
            try {
                java.awt.Desktop.getDesktop().browse(out.toURI());
            } catch (Exception e) {
                System.out.println("Open manually: " + out.getAbsolutePath());
            }
        } catch (Exception e) {
            System.out.println("Could not process file: " + e.getMessage());
        }
    }
}