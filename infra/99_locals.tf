locals {
  product = "${var.prefix}-${var.env_short}"

  apim = {
    name       = "${local.product}-apim"
    rg         = "${local.product}-api-rg"
    # Existing product of the monitoring console (pagopa-infra), shared with the legacy API.
    product_id = "product-nodo-observability"
  }
}

