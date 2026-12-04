--#[with-recursive-00]
-- Counting with UNION ALL
WITH RECURSIVE cnt(n) AS (
    SELECT 1 AS n FROM SIMPLE_T AS t WHERE t.b = 0
    UNION ALL
    SELECT cnt.n + 1 AS n FROM cnt WHERE cnt.n < 5
)
SELECT cnt.n FROM cnt;

--#[with-recursive-01]
-- Hierarchy traversal with a join
WITH RECURSIVE reports(id, name) AS (
    SELECT e.id, e.name FROM EMPLOYEE_T AS e WHERE e.manager_id IS NULL
    UNION ALL
    SELECT e.id, e.name FROM EMPLOYEE_T AS e INNER JOIN reports AS r ON e.manager_id = r.id
)
SELECT r.id, r.name FROM reports AS r;

--#[with-recursive-02]
-- UNION (DISTINCT) and a column list renaming the columns of each operand
WITH RECURSIVE managers(x) AS (
    SELECT e.id AS id FROM EMPLOYEE_T AS e WHERE e.id = 5
    UNION
    SELECT e.manager_id FROM EMPLOYEE_T AS e, managers AS m WHERE e.id = m.x
)
SELECT m.x FROM managers AS m;

--#[with-recursive-03]
-- A recursive element seeded from a non-recursive element that is defined later
WITH RECURSIVE
    tree(id, depth) AS (
        SELECT b.id, 0 FROM roots AS b
        UNION ALL
        SELECT e.id, t.depth + 1 FROM EMPLOYEE_T AS e INNER JOIN tree AS t ON e.manager_id = t.id
    ),
    roots(id) AS (
        SELECT e.id FROM EMPLOYEE_T AS e WHERE e.manager_id IS NULL
    )
SELECT t.id, t.depth FROM tree AS t;

--#[with-recursive-04]
-- A recursive element referenced twice in the query
WITH RECURSIVE cnt(n) AS (
    SELECT 1 FROM SIMPLE_T AS t WHERE t.b = 0
    UNION ALL
    SELECT cnt.n + 1 FROM cnt WHERE cnt.n < 3
)
SELECT c1.n AS n1, c2.n AS n2 FROM cnt AS c1 INNER JOIN cnt AS c2 ON c1.n = c2.n;

--#[with-recursive-05]
-- The recursive operand is cast to the (wider) column type of the non-recursive operand
WITH RECURSIVE cnt(n) AS (
    SELECT CAST(1 AS BIGINT) FROM SIMPLE_T AS t WHERE t.b = 0
    UNION ALL
    SELECT CAST(cnt.n AS INT) + 1 FROM cnt WHERE cnt.n < 5
)
SELECT cnt.n FROM cnt;

--#[with-recursive-06]
-- A WITH RECURSIVE clause without a recursive element keeps RECURSIVE, as it has column lists
WITH RECURSIVE a(x) AS (SELECT t.b FROM SIMPLE_T AS t)
SELECT a.x FROM a;

--#[with-recursive-07]
-- Several non-recursive and recursive operands
WITH RECURSIVE cnt(n) AS (
    SELECT 1 FROM SIMPLE_T AS t WHERE t.b = 0
    UNION ALL
    SELECT 10 FROM SIMPLE_T AS t WHERE t.b = 0
    UNION ALL
    SELECT cnt.n + 1 FROM cnt WHERE cnt.n < 3
    UNION ALL
    SELECT cnt.n + 2 FROM cnt WHERE cnt.n > 9 AND cnt.n < 12
)
SELECT cnt.n FROM cnt;

--#[with-recursive-08]
-- A recursive element within a subquery
SELECT t.b FROM SIMPLE_T AS t
WHERE t.b IN (
    WITH RECURSIVE cnt(n) AS (
        SELECT 0 FROM SIMPLE_T AS s WHERE s.b = 0
        UNION ALL
        SELECT cnt.n + 1 FROM cnt WHERE cnt.n < 1
    )
    SELECT cnt.n FROM cnt
);

--#[with-recursive-09]
-- SELECT DISTINCT in the recursive operand of a UNION ALL
WITH RECURSIVE cnt(n) AS (
    SELECT 1 FROM SIMPLE_T AS t WHERE t.b = 0
    UNION ALL
    SELECT DISTINCT cnt.n + 1 FROM cnt WHERE cnt.n < 3
)
SELECT cnt.n FROM cnt;

--#[with-recursive-10]
-- A delimited element name, referenced with a regular name
WITH RECURSIVE "Cnt"(n) AS (
    SELECT 1 FROM SIMPLE_T AS t WHERE t.b = 0
    UNION ALL
    SELECT c.n + 1 FROM cnt AS c WHERE c.n < 3
)
SELECT c.n FROM "Cnt" AS c;

--#[with-recursive-11]
-- A lateral path over the recursive reference
WITH RECURSIVE expand(arr, x, d) AS (
    SELECT t."array", 0, 0 FROM T AS t
    UNION ALL
    SELECT e."arr", v, e.d + 1 FROM expand AS e, e."arr" AS v WHERE e.d < 1
)
SELECT ex.x FROM expand AS ex;

--#[with-recursive-12]
-- Several non-recursive operands, and a single recursive operand
WITH RECURSIVE cnt(n) AS (
    SELECT 1 FROM SIMPLE_T AS t WHERE t.b = 0
    UNION ALL
    SELECT 10 FROM SIMPLE_T AS t WHERE t.b = 0
    UNION ALL
    SELECT cnt.n + 1 FROM cnt WHERE cnt.n < 3
)
SELECT cnt.n FROM cnt;

--#[with-recursive-13]
-- A single non-recursive operand, and several recursive operands
WITH RECURSIVE cnt(n) AS (
    SELECT 1 FROM SIMPLE_T AS t WHERE t.b = 0
    UNION ALL
    SELECT cnt.n + 1 FROM cnt WHERE cnt.n < 3
    UNION ALL
    SELECT cnt.n + 10 FROM cnt WHERE cnt.n < 2
)
SELECT cnt.n FROM cnt;
