package com.memberrecord.service.worklist;

import java.time.LocalDate;
import java.util.List;

/** How callable members are ranked. Swap or add an implementation to change the ranking. */
public interface WorklistPriorityPolicy {

    /** Changes whenever scores would change, so stored scores can be recognised as stale. */
    String version();

    Score score(WorklistCandidate candidate, LocalDate asOf);
    record Score(int points, List<String> reasons) {
    }
}
