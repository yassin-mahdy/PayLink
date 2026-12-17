package com.paylink.paylink.integration.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink.integration.api.BillerOutcome;
import org.junit.jupiter.api.Test;

class SettlementCsvParserTest {

    private final SettlementCsvParser parser = new SettlementCsvParser();

    @Test
    void validFileBecomesSettlementLines() {
        SettlementParseResult result = parser.parse(
                "PAY-1,TXN-1,SUCCESS\nPAY-2,TXN-2,FAILED\n");

        assertEquals(2, result.lines().size());
        assertEquals(new SettlementLine("PAY-1", "TXN-1", BillerOutcome.SUCCESS), result.lines().get(0));
        assertEquals(BillerOutcome.FAILED, result.lines().get(1).settledOutcome());
        assertTrue(result.rejected().isEmpty());
    }

    @Test
    void headerLineIsSkipped() {
        SettlementParseResult result = parser.parse(
                "paymentReference,billerTransactionReference,status\nPAY-1,TXN-1,SUCCESS");

        assertEquals(1, result.lines().size());
        assertTrue(result.rejected().isEmpty());
    }

    @Test
    void aBadLineIsRejectedAndTheRestOfTheFileIsStillRead() {
        SettlementParseResult result = parser.parse(
                "PAY-1,TXN-1,SUCCESS\nPAY-2,TXN-2\nPAY-3,TXN-3,MAYBE\n,TXN-4,SUCCESS\nPAY-5,TXN-5,FAILED");

        assertEquals(2, result.lines().size());
        assertEquals("PAY-5", result.lines().get(1).paymentReference());
        assertEquals(3, result.rejected().size());
        assertTrue(result.rejected().get(0).startsWith("line 2"));
        assertTrue(result.rejected().get(1).startsWith("line 3"));
        assertTrue(result.rejected().get(2).startsWith("line 4"));
    }

    @Test
    void emptyOrMissingFileGivesNoLines() {
        assertTrue(parser.parse("").lines().isEmpty());
        assertTrue(parser.parse(null).lines().isEmpty());
        assertTrue(parser.parse("  \n \n").rejected().isEmpty());
    }

    @Test
    void spacesBlankLinesAndLowerCaseStatusAreAccepted() {
        SettlementParseResult result = parser.parse(" PAY-1 , TXN-1 , success \n\n");

        assertEquals(1, result.lines().size());
        assertEquals(new SettlementLine("PAY-1", "TXN-1", BillerOutcome.SUCCESS), result.lines().get(0));
    }
}
