# Cloudflare DDoS + WAF + Rate Limiting Configuration for NearFlow API
# Apply via Terraform (`cloudflare` provider v4+) in front of Ktor origin behind TLS 1.3.

variable "cloudflare_zone_id" {
  type = string
}

# 1. Edge Rate Limiting (L7 DDoS Mitigation)
resource "cloudflare_ruleset" "nearflow_rate_limits" {
  zone_id     = var.cloudflare_zone_id
  name        = "NearFlow API Rate Limits"
  description = "Protect OTP, Payment, and Snapshot endpoints at the Cloudflare edge"
  kind        = "zone"
  phase       = "http_ratelimit"

  rules {
    action = "block"
    ratelimit {
      characteristics     = ["cf.colo.id", "ip.src"]
      period              = 60
      requests_per_period = 5
      mitigation_timeout  = 300
    }
    expression  = "(http.host eq \"api.nearflow.app\" and starts_with(http.request.uri.path, \"/api/v1/auth/otp/\"))"
    description = "Edge cap on OTP send/verify per IP (backstops backend 3/min phone limiter)"
    enabled     = true
  }

  rules {
    action = "block"
    ratelimit {
      characteristics     = ["cf.colo.id", "ip.src"]
      period              = 3600
      requests_per_period = 20
      mitigation_timeout  = 1800
    }
    expression  = "(http.host eq \"api.nearflow.app\" and starts_with(http.request.uri.path, \"/api/v1/payments/\"))"
    description = "Edge cap on Razorpay payment endpoints (backstops backend 10/hr per user)"
    enabled     = true
  }

  rules {
    action = "managed_challenge"
    ratelimit {
      characteristics     = ["cf.colo.id", "ip.src"]
      period              = 60
      requests_per_period = 180
      mitigation_timeout  = 120
    }
    expression  = "(http.host eq \"api.nearflow.app\" and starts_with(http.request.uri.path, \"/api/\"))"
    description = "Global API flood protection"
    enabled     = true
  }
}

# 2. Custom WAF Firewall Rules
resource "cloudflare_ruleset" "nearflow_waf_custom" {
  zone_id     = var.cloudflare_zone_id
  name        = "NearFlow API WAF Rules"
  description = "Enforce headers, HTTPS/TLS 1.3, and block unauthenticated/unsigned critical calls"
  kind        = "zone"
  phase       = "http_request_firewall_custom"

  rules {
    action      = "block"
    expression  = "(http.host eq \"api.nearflow.app\" and (http.request.uri.path in {\"/api/v1/payments/razorpay/order\" \"/api/v1/payments/razorpay/verify\"} or http.request.uri.path matches \"^/api/v1/shops/[A-Za-z0-9_-]{2,32}/(subscription/upgrade|read-only|customers/[^/]+/payments)$\") and (not any(http.request.headers[\"authorization\"][*] contains \"Bearer \") or not any(http.request.headers[\"x-nearflow-timestamp\"][*] matches \"^[0-9]{10,15}$\") or not any(http.request.headers[\"x-nearflow-nonce\"][*] matches \"^[A-Za-z0-9_-]{8,128}$\") or not any(http.request.headers[\"x-nearflow-signature\"][*] matches \"^[0-9a-fA-F]{64}$\")))"
    description = "Block critical billing/subscription API calls missing Bearer JWT, timestamp, nonce, or HMAC signature at edge"
    enabled     = true
  }

  rules {
    action      = "block"
    expression  = "(http.host eq \"api.nearflow.app\" and http.request.uri.path eq \"/api/v1/payments/razorpay/webhook\" and not any(http.request.headers[\"x-razorpay-signature\"][*] matches \"^[0-9a-fA-F]{64}$\"))"
    description = "Block Razorpay webhook requests missing 64-hex X-Razorpay-Signature header"
    enabled     = true
  }

  rules {
    action      = "block"
    expression  = "(http.host eq \"api.nearflow.app\" and (lower(http.request.uri.query) contains \"<script\" or lower(http.request.uri.query) contains \"javascript:\" or lower(http.request.body.raw) contains \"<script\" or lower(http.request.body.raw) contains \"javascript:\" or lower(http.request.body.raw) contains \"onerror=\"))"
    description = "Block case-insensitive XSS and script injection payloads at edge"
    enabled     = true
  }
}

# 3. Minimum TLS 1.3 Enforcement & Origin mTLS
resource "cloudflare_zone_settings_override" "nearflow_tls_settings" {
  zone_id = var.cloudflare_zone_id
  settings {
    min_tls_version          = "1.3"
    tls_1_3                  = "zrt"
    ssl                      = "strict"
    always_use_https         = "on"
    automatic_https_rewrites = "on"
    security_level           = "high"
  }
}

resource "cloudflare_authenticated_origin_pulls" "nearflow_aop" {
  zone_id = var.cloudflare_zone_id
  enabled = true
}
