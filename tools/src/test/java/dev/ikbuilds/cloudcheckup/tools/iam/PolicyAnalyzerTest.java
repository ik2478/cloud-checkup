package dev.ikbuilds.cloudcheckup.tools.iam;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PolicyAnalyzerTest {

    private final PolicyAnalyzer analyzer = new PolicyAnalyzer();

    @Test
    void flagsActionStar() {
        String policy = """
                {"Version": "2012-10-17",
                 "Statement": {"Effect": "Allow", "Action": "*", "Resource": "*"}}
                """;

        assertThat(analyzer.findIssues(policy))
                .containsExactly("Statement 1 allows every action (\"Action\": \"*\") on every resource");
    }

    @Test
    void flagsServiceWildcardOnAllResources() {
        String policy = """
                {"Version": "2012-10-17",
                 "Statement": [{"Sid": "DynamoAll", "Effect": "Allow",
                                "Action": ["dynamodb:*"], "Resource": "*"}]}
                """;

        assertThat(analyzer.findIssues(policy))
                .containsExactly("Statement \"DynamoAll\" allows every dynamodb action on every resource (\"dynamodb:*\")");
    }

    @Test
    void flagsNotActionWithAllow() {
        String policy = """
                {"Version": "2012-10-17",
                 "Statement": [{"Effect": "Allow", "NotAction": "iam:*", "Resource": "*"}]}
                """;

        List<String> issues = analyzer.findIssues(policy);
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst()).contains("NotAction");
    }

    @Test
    void ignoresScopedPolicy() {
        String policy = """
                {"Version": "2012-10-17",
                 "Statement": [{"Effect": "Allow",
                                "Action": ["dynamodb:GetItem", "dynamodb:PutItem"],
                                "Resource": "arn:aws:dynamodb:us-east-1:123456789012:table/Orders"}]}
                """;

        assertThat(analyzer.findIssues(policy)).isEmpty();
    }

    @Test
    void ignoresDenyStatements() {
        String policy = """
                {"Version": "2012-10-17",
                 "Statement": [{"Effect": "Deny", "Action": "*", "Resource": "*"}]}
                """;

        assertThat(analyzer.findIssues(policy)).isEmpty();
    }

    @Test
    void reportsUnparseableDocument() {
        assertThat(analyzer.findIssues("not json"))
                .singleElement()
                .asString()
                .startsWith("Could not parse");
    }
}
