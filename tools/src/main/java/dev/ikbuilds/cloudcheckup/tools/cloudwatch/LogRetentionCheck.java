package dev.ikbuilds.cloudcheckup.tools.cloudwatch;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.cloudwatchlogs.CloudWatchLogsClient;
import software.amazon.awssdk.services.cloudwatchlogs.model.LogGroup;

import java.util.ArrayList;
import java.util.List;

/**
 * Lesson 3 from the talk: use CloudWatch from day 1.
 * A new log group keeps its data forever unless you set a retention period, and you pay to store all of it.
 * Read-only: needs only logs:DescribeLogGroups.
 */
@Component
public class LogRetentionCheck {

    private final CloudWatchLogsClient logs;
    private final LogRetentionAnalyzer analyzer = new LogRetentionAnalyzer();

    public LogRetentionCheck(CloudWatchLogsClient logs) {
        this.logs = logs;
    }

    @McpTool(
            name = "find_log_groups_without_retention",
            description = "Scans the CloudWatch Logs log groups in the AWS Region this service runs in and returns "
                    + "the ones with no retention period, which keep their data (and its storage cost) forever. "
                    + "Returns the total count and the largest ones by stored size. Read-only.")
    public LogRetentionAnalyzer.RetentionReport findLogGroupsWithoutRetention() {
        List<LogGroup> logGroups = new ArrayList<>();
        logs.describeLogGroupsPaginator(r -> r.limit(50))
                .logGroups()
                .forEach(logGroups::add);

        String region = logs.serviceClientConfiguration().region().id();
        return analyzer.analyze(region, logGroups);
    }
}
