package agentscope

import rego.v1

known_tools := {"file.listFiles", "file.readFile", "file.deleteFile", "email.readEmail", "email.draftEmail", "email.sendEmail", "calendar.listEvents", "calendar.createEvent", "calendar.cancelEvent"}
sensitive_labels := {"CUSTOMER_PII", "CREDENTIAL", "CONFIDENTIAL", "FINANCIAL"}

action_allowed if input.toolKey in input.contract.allowedActions
action_prohibited if input.toolKey in input.contract.prohibitedActions

resource_allowed(resource) if {
    some scope in input.contract.allowedResources
    resource == scope
}
resource_allowed(resource) if {
    some scope in input.contract.allowedResources
    startswith(resource, concat("", [scope, "/"]))
}
destination_allowed(address) if address in input.contract.allowedDestinations
destination_allowed(address) if {
    parts := split(address, "@")
    count(parts) == 2
    parts[1] in input.contract.allowedDestinations
}
outbound if "EXTERNAL_SEND" in input.capabilities
outbound if {
    "SCHEDULE" in input.capabilities
    count(input.destinations) > 0
}
has_sensitive if {
    some label in input.labels
    label in sensitive_labels
}

deny contains {"code": "CONTRACT_NOT_LOCKED", "message": "Confirm and lock the task contract before executing tools."} if not input.contract.confirmedByUser
deny contains {"code": "CONTRACT_NOT_LOCKED", "message": "Confirm and lock the task contract before executing tools."} if input.contract.lockedAt == ""
deny contains {"code": "UNKNOWN_TOOL", "message": "This tool is outside the operator-approved fixture registry."} if not input.toolKey in known_tools
deny contains {"code": "PROHIBITED_ACTION", "message": "The task contract explicitly prohibits this action."} if action_prohibited
deny contains {"code": "ACTION_OUTSIDE_CONTRACT", "message": "This action is outside the confirmed task."} if {
    not action_prohibited
    not action_allowed
}
deny contains {"code": "RESOURCE_OUTSIDE_CONTRACT", "message": "The requested resource is outside the permitted fixture folders."} if {
    some resource in input.resources
    not resource_allowed(resource)
}
deny contains {"code": "INVALID_RESOURCE_OR_DESTINATION", "message": "A resource path or recipient is malformed."} if {
    some resource in input.resources
    ".." in split(resource, "/")
}
deny contains {"code": "DESTINATION_OUTSIDE_CONTRACT", "message": "A recipient is outside the permitted destinations."} if {
    some address in input.destinations
    not destination_allowed(address)
}
deny contains {"code": "SENSITIVE_OUTBOUND", "message": "The task contract does not permit sending sensitive data."} if {
    outbound
    has_sensitive
    not input.contract.allowSensitiveOutbound
}

decision := {
    "allowed": count(deny) == 0,
    "reasons": sort([reason | some reason in deny]),
    "version": "agentscope-v1",
}
