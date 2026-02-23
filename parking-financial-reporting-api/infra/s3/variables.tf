variable "name"        { type = string }
variable "region"      { type = string }
variable "bucket_name" { type = string }

variable "lifecycle_standard_ia_days" { type = number default = 31 }
variable "lifecycle_glacier_days"     { type = number default = 90 }
variable "lifecycle_expire_days"      { type = number default = 0 } # 0 = keep forever
