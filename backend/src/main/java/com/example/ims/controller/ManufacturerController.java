package com.example.ims.controller;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import com.example.ims.service.ManufacturerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/manufacturers")
@RequiredArgsConstructor
@Slf4j
public class ManufacturerController {

    private final ManufacturerService manufacturerService;
    private final UserRepository userRepository;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<Manufacturer>> getAll(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(manufacturerService.getAll(userDetails.getUsername()));
    }

    @GetMapping("/departments")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<java.util.Map<String, List<String>>> getCompanyDepartmentsAndEmails(
            @RequestParam String companyName,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails != null) {
            User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
            if (user != null && user.getRole() != null && user.getRole().contains("MANUFACTURER")) {
                String userCompany = (user.getManufacturer() != null && user.getManufacturer().getName() != null)
                        ? user.getManufacturer().getName().trim()
                        : (user.getCompanyName() != null ? user.getCompanyName().trim() : "");
                String targetCompany = companyName != null ? companyName.trim() : "";
                if (userCompany.isEmpty() || (!userCompany.equalsIgnoreCase(targetCompany) && !userCompany.contains(targetCompany) && !targetCompany.contains(userCompany))) {
                    log.warn("[SECURITY] Manufacturer user '{}' attempted to query departments for company: '{}'", user.getUsername(), targetCompany);
                    return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
                }
            }
        }
        return ResponseEntity.ok(manufacturerService.getCompanyDepartmentsAndEmails(companyName));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES')")
    public ResponseEntity<Manufacturer> create(@jakarta.validation.Valid @RequestBody Manufacturer manufacturer,
            @AuthenticationPrincipal UserDetails userDetails) {
        manufacturer.setId(null); // Mass Assignment 방어
        return ResponseEntity.ok(manufacturerService.save(manufacturer, userDetails.getUsername()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES')")
    public ResponseEntity<Manufacturer> update(@PathVariable Long id, @jakarta.validation.Valid @RequestBody Manufacturer manufacturer,
            @AuthenticationPrincipal UserDetails userDetails) {
        manufacturer.setId(id);
        return ResponseEntity.ok(manufacturerService.save(manufacturer, userDetails.getUsername()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        manufacturerService.delete(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> restore(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        manufacturerService.restore(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}/hard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> hardDelete(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        manufacturerService.hardDelete(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{id}/scorecard")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'MANUFACTURER')")
    public ResponseEntity<com.example.ims.dto.ManufacturerScorecardDto> getScorecard(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails != null) {
            User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
            if (user != null && user.getRole() != null && user.getRole().contains("MANUFACTURER")) {
                Manufacturer mfr = manufacturerService.getById(id);
                String userCompany = (user.getManufacturer() != null && user.getManufacturer().getName() != null)
                        ? user.getManufacturer().getName().trim()
                        : (user.getCompanyName() != null ? user.getCompanyName().trim() : "");
                String mfrName = mfr != null && mfr.getName() != null ? mfr.getName().trim() : "";
                if (userCompany.isEmpty() || !userCompany.equalsIgnoreCase(mfrName)) {
                    log.warn("[SECURITY] Manufacturer user '{}' (company: '{}') unauthorized scorecard access attempt for ID: {} ('{}')",
                            user.getUsername(), userCompany, id, mfrName);
                    return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
                }
            }
        }
        return ResponseEntity.ok(manufacturerService.getScorecard(id));
    }
}
