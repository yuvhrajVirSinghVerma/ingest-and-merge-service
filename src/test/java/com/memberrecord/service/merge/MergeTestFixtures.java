package com.memberrecord.service.merge;

import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.ClaimEvent;
import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.domain.DataIssue;
import com.memberrecord.domain.MemberSnapshot;
import com.memberrecord.domain.RiskLevel;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

/** Builds snapshots with sensible defaults, so each test shows only what it is about. */
final class MergeTestFixtures {

    private MergeTestFixtures() {
    }

    static Snapshot snapshot(String date) {
        return new Snapshot(LocalDate.parse(date));
    }

    static ClaimEvent closing(CareMeasure measure, String service, String received) {
        return new ClaimEvent("M-001", "claim-" + measure + service + received, measure, LocalDate.parse(service),
                LocalDate.parse(received), true);
    }

    static final class Snapshot {
        private final LocalDate date;
        private String phone = "+17135550100";
        private Integer birthYear = 1960;
        private String careManager = "Ito M.";
        private Set<CareMeasure> gaps = Set.of(CareMeasure.CBP);
        private boolean doNotContact;
        private LocalDate deceased;
        private Instant contactAt;
        private ContactOutcome outcome;
        private Set<DataIssue> issues = Set.of();

        private Snapshot(LocalDate date) {
            this.date = date;
        }

        Snapshot phone(String value) {
            phone = value;
            return this;
        }

        Snapshot birthYear(Integer value) {
            birthYear = value;
            return this;
        }

        Snapshot careManager(String value) {
            careManager = value;
            return this;
        }

        Snapshot gaps(CareMeasure... values) {
            gaps = Set.of(values);
            return this;
        }

        Snapshot doNotContact() {
            doNotContact = true;
            return this;
        }

        Snapshot deceased(String value) {
            deceased = LocalDate.parse(value);
            return this;
        }

        Snapshot contact(String at, ContactOutcome value) {
            contactAt = Instant.parse(at);
            outcome = value;
            return this;
        }

        Snapshot issue(DataIssue value) {
            issues = Set.of(value);
            return this;
        }

        MemberSnapshot build() {
            String hash = String.join("|", "" + phone, "" + birthYear, "" + careManager, "" + gaps.size(),
                    "" + doNotContact, "" + deceased, "" + contactAt);
            return new MemberSnapshot("M-001", date, hash, "First", "Last", "F", birthYear, "en", phone, careManager,
                    RiskLevel.HIGH, gaps, contactAt, outcome, true, false, doNotContact, deceased, issues);
        }
    }
}
