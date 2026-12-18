prefix    = "pagopa"
env       = "uat"
env_short = "u"

tags = {
  CreatedBy   = "Terraform"
  Environment = "Uat"
  Owner       = "pagoPA"
  Source      = "https://github.com/pagopa/pagopa-node-sentinel"
  CostCenter  = "TS310 - PAGAMENTI & SERVIZI"
}

apim_dns_zone_prefix               = "uat.platform"
external_domain                    = "pagopa.it"

frontend_origins  = ["https://haproxy.nodo-aux.internal.uat.platform.pagopa.it"]
rate_limit_calls  = 600
rate_limit_period = 60
# Prerequisite: Entra app registration of the API (README). Set its application id URI:
api_audience = "api://598bf87d-b2d2-4610-89b8-a74f616d06e9"
