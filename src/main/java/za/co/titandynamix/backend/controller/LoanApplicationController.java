package za.co.titandynamix.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import za.co.titandynamix.backend.dto.loan.CustomerRemarkDTO;
import za.co.titandynamix.backend.dto.loan.LoanRequestDTO;
import za.co.titandynamix.backend.dto.loan.LoanResponseDTO;
import za.co.titandynamix.backend.dto.loan.StatusUpdateDTO;
import za.co.titandynamix.backend.service.LoanApplicationService;

import java.util.List;

@RestController
@RequestMapping("/api/loans")
@RequiredArgsConstructor
public class LoanApplicationController {

    private final LoanApplicationService loanService;

    // Customer: Submit new application with nested existing loans
    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<LoanResponseDTO> submitLoan(
            @Valid @RequestBody LoanRequestDTO request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                       .body(loanService.submitApplication(authentication.getName(), request));
    }

    // Customer: View own applications
    @GetMapping("/my-applications")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<List<LoanResponseDTO>> myApplications(Authentication authentication) {
        return ResponseEntity.ok(loanService.getCustomerApplications(authentication.getName()));
    }

    // Customer: Add remark to own application
    @PostMapping("/{id}/remarks")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<LoanResponseDTO> addRemark(
            @PathVariable Long id,
            @Valid @RequestBody CustomerRemarkDTO dto,
            Authentication authentication) {
        return ResponseEntity.ok(loanService.addCustomerRemark(id, authentication.getName(), dto));
    }

    // Banker: View assigned applications
    @GetMapping("/assigned")
    @PreAuthorize("hasRole('BANKER')")
    public ResponseEntity<List<LoanResponseDTO>> assignedApplications(Authentication authentication) {
        return ResponseEntity.ok(loanService.getBankerAssignedApplications(authentication.getName()));
    }

    // Banker: Review & update status
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('BANKER')")
    public ResponseEntity<LoanResponseDTO> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody StatusUpdateDTO dto,
            Authentication authentication) {
        return ResponseEntity.ok(loanService.updateWorkflowStatus(id, authentication.getName(), dto));
    }
}

