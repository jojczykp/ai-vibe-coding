package org.alterbit.smarttasks.util

/** Name of the JWT authentication scheme registered in Ktor's [Authentication] plugin. */
const val JWT_AUTH_SCHEME = "jwt-auth"

/** Maximum number of items allowed per page in paginated list endpoints. */
const val MAX_PAGE_LIMIT = 100

/** Default number of items returned per page when no limit is specified. */
const val DEFAULT_PAGE_LIMIT = 20

/** Minimum valid page number for paginated endpoints. */
const val MIN_PAGE = 1
