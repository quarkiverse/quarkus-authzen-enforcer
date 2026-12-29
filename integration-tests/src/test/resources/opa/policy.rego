# Documents and orders for the interop tests against OPA, which takes the roles from the subject
# property "roles" of the request.
package authzen

default allow := false

has_role(role) if role in input.subject.properties.roles

allow if {
	input.resource.type == "document"
	input.action.name == "read"
	some role in ["viewer", "editor", "admin"]
	has_role(role)
}

allow if {
	input.resource.type == "document"
	input.action.name in ["update", "delete"]
	has_role("admin")
}

allow if {
	input.resource.type == "order"
	input.action.name == "cancel"
	has_role("editor")
}
