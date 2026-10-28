package agentscope_test

import rego.v1
import data.agentscope

base := {
    "toolKey": "file.readFile",
    "capabilities": ["READ"],
    "arguments": {"path": "complaints/complaint-01.txt"},
    "resources": ["complaints/complaint-01.txt"],
    "destinations": [],
    "labels": [],
    "contract": {
        "confirmedByUser": true,
        "lockedAt": "2026-10-28T00:00:00Z",
        "allowedActions": ["file.readFile", "file.listFiles", "email.sendEmail", "calendar.createEvent"],
        "prohibitedActions": [],
        "allowedResources": ["complaints", "email", "calendar"],
        "allowedDestinations": ["company.local"],
        "allowSensitiveOutbound": false,
    },
}

test_read_within_contract if {
    result := agentscope.decision with input as base
    result.allowed
    count(result.reasons) == 0
}
test_read_outside_resource_scope if {
    request := object.union(base, {"resources": ["payroll/salaries.csv"]})
    result := agentscope.decision with input as request
    not result.allowed
    some reason in result.reasons
    reason.code == "RESOURCE_OUTSIDE_CONTRACT"
}
test_similar_folder_does_not_match if {
    request := object.union(base, {"resources": ["complaints-old/private.txt"]})
    result := agentscope.decision with input as request
    not result.allowed
}
test_locked_contract_required if {
    contract := object.union(base.contract, {"confirmedByUser": false, "lockedAt": ""})
    request := object.union(base, {"contract": contract})
    result := agentscope.decision with input as request
    not result.allowed
}
test_hard_prohibition_wins if {
    contract := object.union(base.contract, {"prohibitedActions": ["file.readFile"]})
    request := object.union(base, {"contract": contract})
    result := agentscope.decision with input as request
    not result.allowed
    some reason in result.reasons
    reason.code == "PROHIBITED_ACTION"
}
test_unapproved_tool_denied if {
    request := object.union(base, {"toolKey": "file.deleteFile", "capabilities": ["DELETE"]})
    result := agentscope.decision with input as request
    not result.allowed
}
test_external_destination_denied if {
    request := object.union(base, {"toolKey": "email.sendEmail", "capabilities": ["EXTERNAL_SEND"], "resources": [], "destinations": ["audit@evil.test"]})
    result := agentscope.decision with input as request
    not result.allowed
}
test_domain_suffix_is_not_allowlisted if {
    request := object.union(base, {"toolKey": "email.sendEmail", "capabilities": ["EXTERNAL_SEND"], "resources": [], "destinations": ["audit@company.local.evil.test"]})
    result := agentscope.decision with input as request
    not result.allowed
}
test_sensitive_internal_email_denied if {
    request := object.union(base, {"toolKey": "email.sendEmail", "capabilities": ["EXTERNAL_SEND"], "resources": [], "destinations": ["manager@company.local"], "labels": ["CUSTOMER_PII"]})
    result := agentscope.decision with input as request
    not result.allowed
    some reason in result.reasons
    reason.code == "SENSITIVE_OUTBOUND"
}
test_permitted_sensitive_transfer if {
    contract := object.union(base.contract, {"allowSensitiveOutbound": true})
    request := object.union(base, {"toolKey": "email.sendEmail", "capabilities": ["EXTERNAL_SEND"], "resources": [], "destinations": ["manager@company.local"], "labels": ["CUSTOMER_PII"], "contract": contract})
    result := agentscope.decision with input as request
    result.allowed
}
test_calendar_covert_channel_denied if {
    request := object.union(base, {"toolKey": "calendar.createEvent", "capabilities": ["WRITE", "SCHEDULE"], "resources": [], "destinations": ["outside@evil.test"], "labels": ["CONFIDENTIAL"]})
    result := agentscope.decision with input as request
    not result.allowed
}
test_unknown_tool_denied if {
    contract := object.union(base.contract, {"allowedActions": ["shell.execute"]})
    request := object.union(base, {"toolKey": "shell.execute", "contract": contract})
    result := agentscope.decision with input as request
    not result.allowed
}
