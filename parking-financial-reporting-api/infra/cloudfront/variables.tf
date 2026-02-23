variable "name"            { type = string }
variable "region"          { type = string }
variable "enabled"         { type = bool   default = false }
variable "s3_bucket_name"  { type = string }
variable "s3_prefix"       { type = string default = "reports" }
