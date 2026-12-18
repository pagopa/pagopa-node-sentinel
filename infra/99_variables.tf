# general

variable "prefix" {
  type = string
  validation {
    condition = (
      length(var.prefix) <= 6
    )
    error_message = "Max length is 6 chars."
  }
}

variable "env" {
  type = string
}

variable "env_short" {
  type = string
  validation {
    condition = (
      length(var.env_short) == 1
    )
    error_message = "Length must be 1 chars."
  }
}

variable "tags" {
  type = map(any)
  default = {
    CreatedBy = "Terraform"
  }
}

variable "apim_dns_zone_prefix" {
  type        = string
  default     = null
  description = "The dns subdomain for apim."
}

variable "external_domain" {
  type        = string
  default     = null
  description = "Domain for delegation"
}

variable "frontend_origins" {
  type        = list(string)
  description = "Origins of the Nodo Sentinel console allowed by CORS"
}

variable "api_audience" {
  type        = string
  description = "Application id URI of the Nodo Sentinel API app registration (api://<app-id>), audience of the access token"
}

variable "rate_limit_calls" {
  type        = number
  description = "Calls allowed per caller (token oid) in rate_limit_period"
}

variable "rate_limit_period" {
  type        = number
  description = "Rate limit renewal period, in seconds"
}
