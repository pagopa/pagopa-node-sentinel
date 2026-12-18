prefix    = "pagopa"
env       = "dev"
env_short = "d"

tags = {
  CreatedBy   = "Terraform"
  Environment = "Dev"
  Owner       = "pagoPA"
  Source      = "https://github.com/pagopa/pagopa-node-sentinel"
  CostCenter  = "TS310 - PAGAMENTI & SERVIZI"
}

apim_dns_zone_prefix               = "dev.platform"
external_domain                    = "pagopa.it"

frontend_origins  = ["https://haproxy.nodo-aux.internal.dev.platform.pagopa.it", "http://localhost:4201"]
rate_limit_calls  = 600
rate_limit_period = 60
# Prerequisite: Entra app registration of the API (README). Set its application id URI:
api_audience = "api://37cf8cca-a086-4828-a115-26367dd4c00f"
