public class Issue {
    String key;
    String summary;
    String type;
    String status;
    String epicLink;
    String linkedIssues;

    // list of String[2] where [0]=targetKey, [1]=depType
    java.util.List<String[]> deps = new java.util.ArrayList<>();
}