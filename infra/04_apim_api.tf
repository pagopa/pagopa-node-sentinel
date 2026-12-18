locals {
  repo_name = "pagopa-node-sentinel"

  display_name = "Nodo Sentinel"
  description  = "Real-time monitoring API of the pagoPA Node, used only by the Nodo Sentinel console"
  path         = "ndp/sentinel"

  host = "api.${var.apim_dns_zone_prefix}.${var.external_domain}"
  # HAProxy route of the service (helm/values-*.yaml): only APIM egress is allowed.
  backend_url = "https://haproxy.nodo-aux.internal.${var.env_short == "p" ? "" : "${var.env}."}platform.pagopa.it/pagopa-node-sentinel"

  # The SSE operation exists from change 06-live-updates on.
  sse_operation_id = try(jsondecode(file("../openapi/openapi.json")).paths["/api/events"].get.operationId, "")
}

resource "azurerm_api_management_api_version_set" "api_version_set" {
  name                = format("%s-${local.repo_name}", var.env_short)
  resource_group_name = local.apim.rg
  api_management_name = local.apim.name
  display_name        = local.display_name
  versioning_scheme   = "Segment"
}

module "api_v1" {
  source                = "./.terraform/modules/__v4__/api_management_api"

  name                  = format("%s-${local.repo_name}", var.env_short)
  api_management_name   = local.apim.name
  resource_group_name   = local.apim.rg
  product_ids           = [local.apim.product_id]
  # A browser cannot keep a subscription key: callers are authenticated by their access token.
  subscription_required = false

  version_set_id = azurerm_api_management_api_version_set.api_version_set.id
  api_version    = "v1"

  description  = local.description
  display_name = local.display_name
  path         = local.path
  protocols    = ["https"]

  service_url = null

  content_format = "openapi"
  content_value  = templatefile("../openapi/openapi.json", {
    host = local.host
  })

  xml_content = templatefile("./policy/_base_policy.xml", {
    backend_url       = local.backend_url
    frontend_origins  = var.frontend_origins
    tenant_id         = data.azurerm_client_config.current.tenant_id
    api_audience      = var.api_audience
    rate_limit_calls  = var.rate_limit_calls
    rate_limit_period = var.rate_limit_period
  })
}

resource "azurerm_api_management_api_operation_policy" "sse" {
  for_each = toset(compact([local.sse_operation_id]))

  api_name            = module.api_v1.name
  api_management_name = local.apim.name
  resource_group_name = local.apim.rg
  operation_id        = each.key

  xml_content = file("./policy/sse_policy.xml")
}

