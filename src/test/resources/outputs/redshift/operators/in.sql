--#[in-00]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" IN (1, 2);

--#[in-01]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" IN (1, 2);

--#[in-02]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" IN (1, 2);

--#[in-03]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" NOT IN (1, 2);

--#[in-04]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" NOT IN (1, 2);

--#[in-05]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" NOT IN (1, 2);

--#[in-06]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE ("T"."b", "T"."c") IN ((1, 'hello'), (2, 'world'));

--#[in-07]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE ("T"."b", "T"."c") NOT IN ((1, 'hello'), (2, 'world'));


--#[in-08]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE CASE WHEN get_array_length("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL THEN NULL WHEN array_contains("T"."array", "T"."b") THEN true WHEN (SELECT COUNT(1) FROM "T"."array" AS ___partiql_scribe_in_element___ WHERE ___partiql_scribe_in_element___ IS NULL) > 0 THEN NULL ELSE false END;

--#[in-09]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE NOT (CASE WHEN get_array_length("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL THEN NULL WHEN array_contains("T"."array", "T"."b") THEN true WHEN (SELECT COUNT(1) FROM "T"."array" AS ___partiql_scribe_in_element___ WHERE ___partiql_scribe_in_element___ IS NULL) > 0 THEN NULL ELSE false END);

--#[in-10]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" IN (SELECT "T"."b" FROM "default"."T" AS "T");

--#[in-11]
SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" NOT IN (SELECT "T"."b" FROM "default"."T" AS "T");

--#[in-12]
SELECT CASE WHEN "T"."b" IN (1) THEN true ELSE CAST(NULL AS BOOLEAN) END AS "r" FROM "default"."T" AS "T";

--#[in-13]
SELECT NOT (CASE WHEN "T"."b" IN (1) THEN true ELSE CAST(NULL AS BOOLEAN) END) AS "r" FROM "default"."T" AS "T";

--#[in-16]
SELECT "T"."b", NOT (false) AS "r" FROM "default"."T" AS "T";

--#[in-17]
SELECT "T"."b", NOT (CASE WHEN get_array_length("T"."array") = 0 THEN false WHEN CAST(NULL AS INT) IS NULL OR "T"."array" IS NULL THEN NULL WHEN array_contains("T"."array", CAST(NULL AS INT)) THEN true WHEN (SELECT COUNT(1) FROM "T"."array" AS ___partiql_scribe_in_element___ WHERE ___partiql_scribe_in_element___ IS NULL) > 0 THEN NULL ELSE false END) AS "r" FROM (SELECT "T"."b", "T"."array" FROM "default"."T" AS "T") AS "T";

--#[in-18]
SELECT "T"."b", CASE WHEN get_array_length("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL THEN NULL WHEN array_contains("T"."array", "T"."b") THEN true WHEN (SELECT COUNT(1) FROM "T"."array" AS ___partiql_scribe_in_element___ WHERE ___partiql_scribe_in_element___ IS NULL) > 0 THEN NULL ELSE false END AS "r" FROM (SELECT "T"."b", "T"."array" FROM "default"."T" AS "T") AS "T" WHERE "T"."b" > 0;

--#[in-19]
SELECT "t1"."b", CASE WHEN get_array_length("t1"."array") = 0 THEN false WHEN "t1"."b" IS NULL OR "t1"."array" IS NULL THEN NULL WHEN array_contains("t1"."array", "t1"."b") THEN true WHEN (SELECT COUNT(1) FROM "t1"."array" AS ___partiql_scribe_in_element___ WHERE ___partiql_scribe_in_element___ IS NULL) > 0 THEN NULL ELSE false END AS "r", "t2"."a" FROM (SELECT "t1"."b", "t1"."array" FROM "default"."T" AS "t1") AS "t1" INNER JOIN "default"."T" AS "t2" ON true;

--#[in-20]
SELECT CASE WHEN get_array_length("x"."array") = 0 THEN false WHEN "x"."b" IS NULL OR "x"."array" IS NULL THEN NULL WHEN array_contains("x"."array", "x"."b") THEN true WHEN (SELECT COUNT(1) FROM "x"."array" AS ___partiql_scribe_in_element___ WHERE ___partiql_scribe_in_element___ IS NULL) > 0 THEN NULL ELSE false END AS "r" FROM (SELECT "T"."a", "T"."b", "T"."c", "T"."d", "T"."x", "T"."array", "T"."z", "T"."v", "T"."timestamp_1", "T"."timestamp_2" FROM "default"."T" AS "T") AS "x";

--#[in-21]
SELECT (SELECT count(1) AS "_1" FROM "default"."T1".b AS "e") AS "n" FROM "default"."T1" AS "T1";

--#[in-23]
(SELECT CASE WHEN get_array_length("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL THEN NULL WHEN array_contains("T"."array", "T"."b") THEN true WHEN (SELECT COUNT(1) FROM "T"."array" AS ___partiql_scribe_in_element___ WHERE ___partiql_scribe_in_element___ IS NULL) > 0 THEN NULL ELSE false END AS "r" FROM (SELECT "T"."b", "T"."array" FROM "default"."T" AS "T") AS "T") UNION ALL (SELECT CASE WHEN get_array_length("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL THEN NULL WHEN array_contains("T"."array", "T"."b") THEN true WHEN (SELECT COUNT(1) FROM "T"."array" AS ___partiql_scribe_in_element___ WHERE ___partiql_scribe_in_element___ IS NULL) > 0 THEN NULL ELSE false END AS "r" FROM (SELECT "T"."b", "T"."array" FROM "default"."T" AS "T") AS "T");

--#[in-24]
SELECT "T"."b", count(1) AS "n", CASE WHEN get_array_length("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL THEN NULL WHEN array_contains("T"."array", "T"."b") THEN true WHEN (SELECT COUNT(1) FROM "T"."array" AS ___partiql_scribe_in_element___ WHERE ___partiql_scribe_in_element___ IS NULL) > 0 THEN NULL ELSE false END AS "r" FROM (SELECT "T"."b", "T"."array" FROM "default"."T" AS "T") AS "T" GROUP BY "T"."b", "T"."array";
