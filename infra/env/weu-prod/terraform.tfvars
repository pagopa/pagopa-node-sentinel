prefix    = "pagopa"
env       = "prod"
env_short = "p"

tags = {
  CreatedBy   = "Terraform"
  Environment = "Prod"
  Owner       = "pagoPA"
  Source      = "https://github.com/pagopa/pagopa-node-sentinel"
  CostCenter  = "TS310 - PAGAMENTI & SERVIZI"
}

apim_dns_zone_prefix               = "platform"
external_domain                    = "pagopa.it"

frontend_origins  = ["https://haproxy.nodo-aux.internal.platform.pagopa.it"]
rate_limit_calls  = 600
rate_limit_period = 60
# Prerequisite: Entra app registration of the API (README). Set its application id URI:
api_audience = "api://0e79c251-fd4f-4600-aa77-312e4ce68c72"
