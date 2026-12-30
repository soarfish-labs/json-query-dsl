CREATE TABLE customer (
    id INT, display_name VARCHAR(30), city VARCHAR(30), status VARCHAR(20),
    tenant_id INT NOT NULL, PRIMARY KEY (tenant_id, id)
);
CREATE TABLE purchase (
    id INT PRIMARY KEY, customer_id INT, amount DECIMAL(10, 2), status VARCHAR(20),
    tenant_id INT NOT NULL, deleted INT NOT NULL
);
CREATE TABLE refund (id INT PRIMARY KEY, purchase_id INT, amount DECIMAL(10, 2));

INSERT INTO customer VALUES
    (1, 'Alice', 'Shanghai', 'ACTIVE', 10),
    (2, 'Bo', 'Beijing', 'ACTIVE', 10),
    (3, 'Chen', 'Shanghai', 'INACTIVE', 10),
    (4, 'Dan', NULL, 'ACTIVE', 20),
    (5, 'Amy', 'Chengdu', 'ACTIVE', 20);

-- 订单 102 与 Alice 的租户不同，Dan 的订单 105 已逻辑删除。
INSERT INTO purchase VALUES
    (101, 1, 120, 'PAID', 10, 0),
    (102, 1, 80, 'PAID', 20, 0),
    (103, 2, 200, 'PAID', 10, 0),
    (104, 3, 60, 'CANCELLED', 10, 0),
    (105, 4, 30, 'PAID', 20, 1),
    (106, 2, 110, 'PAID', 10, 0);

-- 退款 203 找不到对应订单，供外连接对账。
INSERT INTO refund VALUES (201, 101, 20), (202, 104, 60), (203, 909, 10);
