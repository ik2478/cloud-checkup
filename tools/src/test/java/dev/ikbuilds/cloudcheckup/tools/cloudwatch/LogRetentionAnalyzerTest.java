package dev.ikbuilds.cloudcheckup.tools.cloudwatch;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.cloudwatchlogs.model.LogGroup;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LogRetentionAnalyzerTest {

    private final LogRetentionAnalyzer analyzer = new LogRetentionAnalyzer();

    private static LogGroup group(String name, Integer retentionDays, Long storedBytes) {
        return LogGroup.builder()
                .logGroupName(name)
                .retentionInDays(retentionDays)
                .storedBytes(storedBytes)
                .build();
    }

    @Test
    void flagsOnlyGroupsWithNoRetention() {
        var report = analyzer.analyze("us-east-1", List.of(
                group("/aws/lambda/orders", null, 5_000L),
                group("/aws/lambda/payments", 30, 9_000L),
                group("/ecs/api", null, 1_000L)));

        assertThat(report.region()).isEqualTo("us-east-1");
        assertThat(report.logGroupsScanned()).isEqualTo(3);
        assertThat(report.logGroupsWithNoRetention()).isEqualTo(2);
        assertThat(report.totalStoredBytesWithNoRetention()).isEqualTo(6_000L);
        assertThat(report.findings())
                .extracting(LogRetentionAnalyzer.Finding::logGroupName)
                .containsExactly("/aws/lambda/orders", "/ecs/api");   // largest first
    }

    @Test
    void reportsNothingWhenEveryGroupHasRetention() {
        var report = analyzer.analyze("us-east-1", List.of(
                group("/aws/lambda/orders", 14, 5_000L),
                group("/ecs/api", 90, 1_000L)));

        assertThat(report.logGroupsWithNoRetention()).isZero();
        assertThat(report.findings()).isEmpty();
    }

    @Test
    void treatsMissingStoredBytesAsZero() {
        var report = analyzer.analyze("us-east-1", List.of(group("/new/group", null, null)));

        assertThat(report.totalStoredBytesWithNoRetention()).isZero();
        assertThat(report.findings()).singleElement()
                .extracting(LogRetentionAnalyzer.Finding::storedBytes)
                .isEqualTo(0L);
    }

    @Test
    void capsFindingsButCountsEverything() {
        List<LogGroup> groups = new ArrayList<>();
        for (int i = 0; i < LogRetentionAnalyzer.MAX_FINDINGS + 10; i++) {
            groups.add(group("/group/" + i, null, (long) i));
        }

        var report = analyzer.analyze("us-east-1", groups);

        assertThat(report.logGroupsWithNoRetention()).isEqualTo(LogRetentionAnalyzer.MAX_FINDINGS + 10);
        assertThat(report.findings()).hasSize(LogRetentionAnalyzer.MAX_FINDINGS);
    }
}
