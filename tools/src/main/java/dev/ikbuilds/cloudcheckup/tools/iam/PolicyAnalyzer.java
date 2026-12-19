package dev.ikbuilds.cloudcheckup.tools.iam;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds overly broad "Allow" statements in an IAM policy document.
 * Pure logic with no AWS calls, so it's easy to unit test.
 */
public class PolicyAnalyzer {

    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Returns one human-readable issue per broad statement. An empty list means none were found.
     *
     * @param policyJson the policy document as JSON (already URL-decoded)
     */
    public List<String> findIssues(String policyJson) {
        JsonNode root;
        try {
            root = mapper.readTree(policyJson);
        } catch (JsonProcessingException e) {
            return List.of("Could not parse the policy document: " + e.getOriginalMessage());
        }

        List<String> issues = new ArrayList<>();
        int index = 0;
        for (JsonNode statement : asList(root.path("Statement"))) {
            index++;
            if (!"Allow".equals(statement.path("Effect").asText())) {
                continue;
            }
            String label = statement.hasNonNull("Sid")
                    ? "Statement \"" + statement.get("Sid").asText() + "\""
                    : "Statement " + index;

            List<String> actions = asStrings(statement.path("Action"));
            List<String> resources = asStrings(statement.path("Resource"));
            boolean allResources = resources.contains("*");

            if (actions.contains("*")) {
                issues.add(label + " allows every action (\"Action\": \"*\")"
                        + (allResources ? " on every resource" : ""));
                continue;
            }
            if (statement.has("NotAction")) {
                issues.add(label + " uses \"NotAction\" with \"Allow\", which allows everything not listed");
                continue;
            }
            if (allResources) {
                for (String action : actions) {
                    if (action.endsWith(":*")) {
                        issues.add(label + " allows every " + action.substring(0, action.length() - 2)
                                + " action on every resource (\"" + action + "\")");
                    }
                }
            }
        }
        return issues;
    }

    /** IAM allows a single statement object or an array of statements. */
    private static List<JsonNode> asList(JsonNode node) {
        List<JsonNode> list = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(list::add);
        } else if (node.isObject()) {
            list.add(node);
        }
        return list;
    }

    /** IAM allows a single string or an array of strings for Action and Resource. */
    private static List<String> asStrings(JsonNode node) {
        List<String> list = new ArrayList<>();
        if (node.isTextual()) {
            list.add(node.asText());
        } else if (node.isArray()) {
            node.forEach(n -> list.add(n.asText()));
        }
        return list;
    }
}
