-- tests translations of type names across dialects.

-- <character string type>
--#[cast-00]
SELECT CAST('abc' AS VARCHAR) AS "res" FROM "default"."T" AS "T";

--#[cast-01]
SELECT CAST('abc' AS VARCHAR(5)) AS "res" FROM "default"."T" AS "T";

--#[cast-02]
SELECT CAST('abc' AS CHAR) AS "res" FROM "default"."T" AS "T";

--#[cast-03]
SELECT CAST('abc' AS CHAR(5)) AS "res" FROM "default"."T" AS "T";

--#[cast-04]
SELECT CAST('abc' AS VARCHAR) AS "res" FROM "default"."T" AS "T";

--#[cast-05]
SELECT CAST('abc' AS VARCHAR(5)) AS "res" FROM "default"."T" AS "T";

--#[cast-06]
SELECT CAST('abc' AS VARCHAR) AS "res" FROM "default"."T" AS "T";

-- <numeric type> - <exact numeric type>
--#[cast-07]
SELECT CAST(1 AS DECIMAL) AS "res" FROM "default"."T" AS "T";

--#[cast-08]
SELECT CAST(1 AS DECIMAL(5)) AS "res" FROM "default"."T" AS "T";

--#[cast-09]
SELECT CAST(1 AS DECIMAL(5,2)) AS "res" FROM "default"."T" AS "T";

--#[cast-10]
SELECT CAST(1 AS DECIMAL) AS "res" FROM "default"."T" AS "T";

--#[cast-11]
SELECT CAST(1 AS DECIMAL(5)) AS "res" FROM "default"."T" AS "T";

--#[cast-12]
SELECT CAST(1 AS DECIMAL(5,2)) AS "res" FROM "default"."T" AS "T";

--#[cast-13]
SELECT CAST(1 AS DECIMAL) AS "res" FROM "default"."T" AS "T";

--#[cast-14]
SELECT CAST(1 AS DECIMAL(5)) AS "res" FROM "default"."T" AS "T";

--#[cast-15]
SELECT CAST(1 AS DECIMAL(5,2)) AS "res" FROM "default"."T" AS "T";

--#[cast-16]
SELECT CAST(1 AS BIGINT) AS "res" FROM "default"."T" AS "T";

--#[cast-17]
SELECT CAST(1 AS BIGINT) AS "res" FROM "default"."T" AS "T";

--#[cast-18]
SELECT CAST(1 AS BIGINT) AS "res" FROM "default"."T" AS "T";

--#[cast-19]
SELECT CAST(1 AS INT) AS "res" FROM "default"."T" AS "T";

--#[cast-20]
SELECT CAST(1 AS INT) AS "res" FROM "default"."T" AS "T";

--#[cast-21]
SELECT CAST(1 AS INT) AS "res" FROM "default"."T" AS "T";

--#[cast-22]
SELECT CAST(1 AS INT) AS "res" FROM "default"."T" AS "T";

--#[cast-23]
SELECT CAST(1 AS SMALLINT) AS "res" FROM "default"."T" AS "T";

--#[cast-24]
SELECT CAST(1 AS SMALLINT) AS "res" FROM "default"."T" AS "T";

--#[cast-25]
SELECT CAST(1 AS SMALLINT) AS "res" FROM "default"."T" AS "T";

--#[cast-26]
SELECT CAST(1 AS TINYINT) AS "res" FROM "default"."T" AS "T";

-- <numeric type> - <approximate numeric type>
--#[cast-27]
SELECT CAST(1 AS REAL) AS "res" FROM "default"."T" AS "T";

--#[cast-28]
SELECT CAST(1 AS REAL) AS "res" FROM "default"."T" AS "T";

--#[cast-29]
SELECT CAST(1 AS DOUBLE) AS "res" FROM "default"."T" AS "T";

-- <boolean type>
--#[cast-30]
SELECT CAST(true AS BOOLEAN) AS "res" FROM "default"."T" AS "T";

--#[cast-31]
SELECT CAST(true AS BOOLEAN) AS "res" FROM "default"."T" AS "T";

-- <datetime type>
--#[cast-32]
SELECT CAST("T"."timestamp_1" AS DATE) AS "res" FROM "default"."T" AS "T";

--#[cast-33]
SELECT CAST("T"."timestamp_1" AS TIME) AS "res" FROM "default"."T" AS "T";

--#[cast-34]
SELECT CAST("T"."timestamp_1" AS TIME) AS "res" FROM "default"."T" AS "T";

--#[cast-35]
SELECT CAST("T"."timestamp_1" AS TIME WITH TIME ZONE) AS "res" FROM "default"."T" AS "T";

--#[cast-36]
SELECT CAST("T"."timestamp_1" AS TIME WITH TIME ZONE) AS "res" FROM "default"."T" AS "T";

--#[cast-37]
SELECT CAST("T"."timestamp_1" AS TIMESTAMP) AS "res" FROM "default"."T" AS "T";

--#[cast-38]
SELECT CAST("T"."timestamp_1" AS TIMESTAMP) AS "res" FROM "default"."T" AS "T";

--#[cast-39]
SELECT CAST("T"."timestamp_1" AS TIMESTAMP WITH TIME ZONE) AS "res" FROM "default"."T" AS "T";

--#[cast-40]
SELECT CAST("T"."timestamp_1" AS TIMESTAMP WITH TIME ZONE) AS "res" FROM "default"."T" AS "T";

-- INTERVAL YEAR-MONTH
--#[cast-41]
[ScribeException{code=INVALID_PLAN}];

--#[cast-42]
[ScribeException{code=INVALID_PLAN}];

--#[cast-43]
[ScribeException{code=INVALID_PLAN}];

--#[cast-44]
[ScribeException{code=INVALID_PLAN}];

--#[cast-45]
SELECT CAST("T"."col_y2mon" AS INTERVAL) AS "res" FROM "default"."T_INTERVALS" AS "T";

-- DuckDB does not support precision on datetime fields
--#[cast-46]
SELECT CAST("T"."col_y2mon" AS INTERVAL) AS "res" FROM "default"."T_INTERVALS" AS "T";

-- INTERVAL DAY-TIME
--#[cast-47]
[ScribeException{code=INVALID_PLAN}];

--#[cast-48]
[ScribeException{code=INVALID_PLAN}];

--#[cast-49]
[ScribeException{code=INVALID_PLAN}];

--#[cast-50]
[ScribeException{code=INVALID_PLAN}];

--#[cast-51]
[ScribeException{code=INVALID_PLAN}];

--#[cast-52]
[ScribeException{code=INVALID_PLAN}];

--#[cast-53]
[ScribeException{code=INVALID_PLAN}];

--#[cast-54]
[ScribeException{code=INVALID_PLAN}];

--#[cast-55]
[ScribeException{code=INVALID_PLAN}];

--#[cast-56]
[ScribeException{code=INVALID_PLAN}];

--#[cast-57]
[ScribeException{code=INVALID_PLAN}];

--#[cast-58]
[ScribeException{code=INVALID_PLAN}];

--#[cast-59]
[ScribeException{code=INVALID_PLAN}];

--#[cast-60]
SELECT CAST("T"."col_d2s" AS INTERVAL) AS "res" FROM "default"."T_INTERVALS" AS "T";

-- DuckDB does not support precision on datetime fields
--#[cast-61]
SELECT CAST("T"."col_d2s" AS INTERVAL) AS "res" FROM "default"."T_INTERVALS" AS "T";

-- DuckDB does not support precision on datetime fields
--#[cast-62]
SELECT CAST("T"."col_d2s" AS INTERVAL) AS "res" FROM "default"."T_INTERVALS" AS "T";

-- DuckDB does not support precision on datetime fields
--#[cast-63]
SELECT CAST("T"."col_d2s" AS INTERVAL) AS "res" FROM "default"."T_INTERVALS" AS "T";

--#[cast-64]
[ScribeException{code=INVALID_PLAN}];

--#[cast-65]
[ScribeException{code=INVALID_PLAN}];

--#[cast-66]
[ScribeException{code=INVALID_PLAN}];

--#[cast-67]
[ScribeException{code=INVALID_PLAN}];

--#[cast-68]
[ScribeException{code=INVALID_PLAN}];

--#[cast-69]
[ScribeException{code=INVALID_PLAN}];

--#[cast-70]
[ScribeException{code=INVALID_PLAN}];

--#[cast-71]
[ScribeException{code=INVALID_PLAN}];

--#[cast-72]
[ScribeException{code=INVALID_PLAN}];

--#[cast-73]
[ScribeException{code=INVALID_PLAN}];

-- Test precision during cast, transcribed result should preserve previous precision if possible

--#[cast-74]
SELECT CAST(TIMESTAMP '2023-01-15 12:30:45' AS TIMESTAMP WITH TIME ZONE) > TIMESTAMPTZ '2023-01-15 10:15:30+08:00' AS "_1" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-75]
SELECT CAST(TIMESTAMP '2023-01-15 12:30:45' AS TIMESTAMP WITH TIME ZONE) > TIMESTAMPTZ '2023-01-15 10:15:30+08:00' AS "_1" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-76]
SELECT CAST(TIMESTAMP '2023-01-15 12:30:45' AS TIMESTAMP WITH TIME ZONE) > TIMESTAMPTZ '2023-01-15 10:15:30+08:00' AS "_1" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-77]
SELECT CAST(TIMESTAMP '2023-01-15 12:30:45' AS TIMESTAMP WITH TIME ZONE) > TIMESTAMPTZ '2023-01-15 10:15:30+08:00' AS "_1" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-78]
SELECT CAST(TIMESTAMP '2023-01-15 12:30:45' AS TIMESTAMP WITH TIME ZONE) > TIMESTAMPTZ '2023-01-15 10:15:30+08:00' AS "_1" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-79]
SELECT CAST(TIMESTAMP '2023-01-15 12:30:45' AS TIMESTAMP WITH TIME ZONE) > TIMESTAMPTZ '2023-01-15 10:15:30+08:00' AS "_1" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-80]
SELECT CAST(TIMESTAMP '2023-01-15 12:30:45' AS TIMESTAMP WITH TIME ZONE) > TIMESTAMPTZ '2023-01-15 10:15:30+08:00' AS "_1" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-81]
SELECT CAST(TIMESTAMP '2023-01-15 12:30:45' AS TIMESTAMP WITH TIME ZONE) > TIMESTAMPTZ '2023-01-15 10:15:30+08:00' AS "_1" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-82]
SELECT CAST(max("T"."col_timestamp") AS DATE) AS "res" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-83]
SELECT CAST(min("T"."col_date") AS TIMESTAMP) AS "res" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-84]
SELECT CAST(max("T"."col_string") AS VARCHAR(5)) AS "res" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-85]
SELECT CAST(min("T"."col_char") AS VARCHAR) AS "res" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-86]
SELECT CAST(max("T"."col_bool") AS VARCHAR) AS "res" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-87]
SELECT CAST(max("T"."col_d2s") AS INTERVAL) AS "res" FROM "default"."T_INTERVALS" AS "T";

--#[cast-88]
SELECT "T"."col_int32" AS "res" FROM "default"."T_ALL_TYPES" AS "T" INNER JOIN (SELECT max("T2"."col_date") AS "m" FROM "default"."T_ALL_TYPES" AS "T2") AS "M" ON true WHERE "T"."col_date" = "M"."m";

--#[cast-89]
SELECT "T"."col_int32" AS "res" FROM "default"."T_ALL_TYPES" AS "T" INNER JOIN (SELECT max("T2"."col_timestamp") AS "m" FROM "default"."T_ALL_TYPES" AS "T2") AS "M" ON true WHERE "T"."col_timestamp" < "M"."m";

--#[cast-90]
SELECT "T"."col_int32" AS "res" FROM "default"."T_ALL_TYPES" AS "T" INNER JOIN (SELECT min("T2"."col_time") AS "m" FROM "default"."T_ALL_TYPES" AS "T2") AS "M" ON true WHERE "T"."col_time" = "M"."m";

--#[cast-91]
SELECT "T"."col_int32" AS "res" FROM "default"."T_ALL_TYPES" AS "T" INNER JOIN (SELECT max("T2"."col_timestampz") AS "m" FROM "default"."T_ALL_TYPES" AS "T2") AS "M" ON true WHERE "T"."col_timestampz" >= "M"."m";

--#[cast-92]
SELECT "T"."col_int32" AS "res" FROM "default"."T_ALL_TYPES" AS "T" INNER JOIN (SELECT max("T2"."col_string") AS "m" FROM "default"."T_ALL_TYPES" AS "T2") AS "M" ON true WHERE "T"."col_string" = "M"."m";

--#[cast-93]
SELECT "T"."col_y" AS "res" FROM "default"."T_INTERVALS" AS "T" INNER JOIN (SELECT min("T2"."col_d") AS "m" FROM "default"."T_INTERVALS" AS "T2") AS "M" ON true WHERE "T"."col_d" = "M"."m";

--#[cast-94]
SELECT max("T"."col_date") + INTERVAL '1' DAY AS "res" FROM "default"."T_ALL_TYPES" AS "T";

--#[cast-95]
SELECT NULLIF(max("T"."col_timestamp"), "T"."col_timestamp") AS "res" FROM "default"."T_ALL_TYPES" AS "T" GROUP BY "T"."col_timestamp";
