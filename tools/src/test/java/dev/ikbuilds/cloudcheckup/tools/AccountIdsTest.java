package dev.ikbuilds.cloudcheckup.tools;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AccountIdsTest {

    @Test
    void masksAccountIdInIamArn() {
        assertThat(AccountIds.mask("arn:aws:iam::123456789012:policy/LambdaAllAccess"))
                .isEqualTo("arn:aws:iam::************:policy/LambdaAllAccess");
    }

    @Test
    void masksAccountIdInRegionalArn() {
        assertThat(AccountIds.mask("arn:aws:dynamodb:us-east-1:123456789012:table/Orders"))
                .isEqualTo("arn:aws:dynamodb:us-east-1:************:table/Orders");
    }

    @Test
    void keepsArnWithoutAccountId() {
        assertThat(AccountIds.mask("arn:aws:s3:::reports-202612210000"))
                .isEqualTo("arn:aws:s3:::reports-202612210000");
    }
}
