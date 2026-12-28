package dev.ikbuilds.cloudcheckup.tools;

import java.util.regex.Pattern;

/**
 * Hides AWS account IDs in ARNs. Checks call this before they return a result,
 * so the model never sees the account ID and can't repeat it in an answer.
 */
public final class AccountIds {

    // The account ID is the 12-digit field between two colons in an ARN
    private static final Pattern ACCOUNT_ID = Pattern.compile("(?<=:)\\d{12}(?=:)");

    private AccountIds() {
    }

    public static String mask(String arn) {
        return ACCOUNT_ID.matcher(arn).replaceAll("************");
    }
}
