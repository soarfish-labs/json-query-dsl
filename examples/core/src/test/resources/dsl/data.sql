CREATE TABLE customer (id INT PRIMARY KEY, display_name VARCHAR(30), city VARCHAR(30), status VARCHAR(20));
CREATE TABLE purchase (id INT PRIMARY KEY, customer_id INT, amount DECIMAL(10, 2), status VARCHAR(20));
CREATE TABLE refund (id INT PRIMARY KEY, purchase_id INT, amount DECIMAL(10, 2));

INSERT INTO customer VALUES
    (1, 'Alice', 'Shanghai', 'ACTIVE'),
    (2, 'Bo', 'Beijing', 'ACTIVE'),
    (3, 'Chen', 'Shanghai', 'INACTIVE'),
    (4, 'Dan', NULL, 'ACTIVE'),
    (5, 'Amy', 'Chengdu', 'ACTIVE');

INSERT INTO purchase VALUES
    (101, 1, 120, 'PAID'),
    (102, 1, 80, 'PAID'),
    (103, 2, 200, 'PAID'),
    (104, 3, 60, 'CANCELLED'),
    (105, 4, 30, 'PAID'),
    (106, 2, 110, 'PAID');

-- 退款 203 找不到对应订单，供外连接对账。
INSERT INTO refund VALUES (201, 101, 20), (202, 104, 60), (203, 909, 10);
