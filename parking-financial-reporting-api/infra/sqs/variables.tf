variable "name"  { type = string }          # e.g., "reporting-jobs"
variable "region" { type = string }

variable "visibility_timeout_seconds" { type = number default = 600 }  # worker extends while running
variable "receive_wait_time_seconds"  { type = number default = 20 }   # long polling
variable "max_receive_count"          { type = number default = 5 }
variable "dlq_retention_seconds"      { type = number default = 1209600 } # 14 days
