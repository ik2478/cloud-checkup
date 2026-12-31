package dev.ikbuilds.cloudcheckup.tools.cloudwatch;

import software.amazon.awssdk.services.cloudwatchlogs.model.LogGroup;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Finds log groups with no retention period. Pure logic with no AWS calls, so it's easy to unit test.
 */
public class LogRetentionAnalyzer {

    /** Caps the findings sent to the model, which keeps answers short and Bedrock costs down. */
    static final int MAX_FINDINGS = 25;

    public RetentionReport analyze(String region, List<LogGroup> logGroups) {
        List<LogGroup> neverExpire = logGroups.stream()
                .filter(group -> group.retentionInDays() == null)
                .toList();

        long totalBytes = neverExpire.stream()
                .map(LogGroup::storedBytes)
                .filter(Objects::nonNull)
                .mapToLong(Long::longValue)
                .sum();

        // Largest first: those cost the most to keep forever
        List<Finding> findings = neverExpire.stream()
                .sorted(Comparator.comparing(
                        (LogGroup group) -> group.storedBytes() == null ? 0L : group.storedBytes())
                        .reversed())
                .limit(MAX_FINDINGS)
                .map(group -> new Finding(
                        group.logGroupName(),
                        group.storedBytes() == null ? 0L : group.storedBytes()))
                .toList();

        return new RetentionReport(region, logGroups.size(), neverExpire.size(), totalBytes, findings);
    }

    /**
     * @param storedBytes the size AWS reports for the log group. AWS updates it periodically, so treat it as an estimate.
     */
    public record Finding(String logGroupName, long storedBytes) {
    }

    /**
     * @param findings the largest log groups with no retention, at most {@value #MAX_FINDINGS}
     */
    public record RetentionReport(String region,
                                  int logGroupsScanned,
                                  int logGroupsWithNoRetention,
                                  long totalStoredBytesWithNoRetention,
                                  List<Finding> findings) {
    }
}
