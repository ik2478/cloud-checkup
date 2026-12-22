package dev.ikbuilds.cloudcheckup.tools.iam;

import dev.ikbuilds.cloudcheckup.tools.AccountIds;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.iam.IamClient;
import software.amazon.awssdk.services.iam.model.Policy;
import software.amazon.awssdk.services.iam.model.PolicyScopeType;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Lesson 1 from the talk: apply least privilege.
 * Scans customer managed IAM policies for wildcard permissions. Read-only:
 * needs only iam:ListPolicies and iam:GetPolicyVersion.
 */
@Component
public class IamWildcardCheck {

    private final IamClient iam;
    private final PolicyAnalyzer analyzer = new PolicyAnalyzer();

    public IamWildcardCheck(IamClient iam) {
        this.iam = iam;
    }

    @McpTool(
            name = "find_wildcard_iam_policies",
            description = "Scans the customer managed IAM policies in this AWS account and returns the ones whose "
                    + "default version allows every action (\"Action\": \"*\"), uses NotAction with Allow, or allows "
                    + "a whole service (for example \"s3:*\") on every resource. Read-only.")
    public WildcardReport findWildcardIamPolicies() {
        List<Finding> findings = new ArrayList<>();
        int scanned = 0;

        // LOCAL = customer managed policies only. AWS managed policies are out of your control.
        for (Policy policy : iam.listPoliciesPaginator(r -> r.scope(PolicyScopeType.LOCAL)).policies()) {
            scanned++;
            String encoded = iam.getPolicyVersion(r -> r
                            .policyArn(policy.arn())
                            .versionId(policy.defaultVersionId()))
                    .policyVersion()
                    .document();
            // IAM returns policy documents URL-encoded
            String json = URLDecoder.decode(encoded, StandardCharsets.UTF_8);

            List<String> issues = analyzer.findIssues(json);
            if (!issues.isEmpty()) {
                findings.add(new Finding(policy.policyName(), AccountIds.mask(policy.arn()),
                        policy.attachmentCount(), issues));
            }
        }
        return new WildcardReport(scanned, findings);
    }

    public record Finding(String policyName, String arn, Integer attachmentCount, List<String> issues) {
    }

    public record WildcardReport(int policiesScanned, List<Finding> findings) {
    }
}
