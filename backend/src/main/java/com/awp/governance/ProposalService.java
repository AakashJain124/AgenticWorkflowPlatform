package com.awp.governance;

import com.awp.application.ApplicationService;
import com.awp.application.PlatformApplication;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@Service
public class ProposalService {
    private final ActionProposalRepository proposals;
    private final ApplicationService applications;
    public ProposalService(ActionProposalRepository proposals, ApplicationService applications) {
        this.proposals = proposals; this.applications = applications;
    }
    @Transactional
    public ActionProposal create(String applicationId, Map<String, Object> fields, String actor) {
        PlatformApplication app = applications.get(applicationId);
        if (!app.getCreatedBy().equals(actor))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the application owner may propose changes");
        return proposals.save(new ActionProposal(applicationId, actor,
                fields == null ? applications.fields(app) : fields, "SUBMIT_FOR_REVIEW"));
    }
    public ActionProposal confirm(String proposalId, String actor) {
        ActionProposal proposal = find(proposalId);
        if (!proposal.getOwner().equals(actor))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Proposal confirmation belongs to another employee");
        if ("EXECUTED".equals(proposal.getStatus())) return proposal;
        if (!"PENDING".equals(proposal.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Proposal is not pending");
        proposal.confirm(actor);
        proposals.save(proposal);
        try {
            applications.update(proposal.getApplicationId(), proposal.getProposedFields());
            applications.submit(proposal.getApplicationId(), actor);
            proposal.executed();
            proposals.save(proposal);
            return proposal;
        } catch (RuntimeException e) {
            proposal.failed();
            proposals.save(proposal);
            throw e;
        }
    }
    @Transactional
    public ActionProposal reject(String proposalId, String actor) {
        ActionProposal proposal = find(proposalId);
        if (!proposal.getOwner().equals(actor))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Proposal belongs to another employee");
        if (!"PENDING".equals(proposal.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Proposal is not pending");
        proposal.reject();
        return proposal;
    }
    private ActionProposal find(String id) {
        return proposals.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proposal not found"));
    }
}
