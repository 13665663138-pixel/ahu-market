"""Initialize ONLY an empty, remote cloud database, over verified TLS."""
import argparse
import getpass
import ipaddress
import os
from pathlib import Path
import re
import socket
import ssl
import sys

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--initialize-empty-cloud-database', action='store_true', required=True)
parser.add_argument('--ca', help='Optional cloud provider CA certificate file')
args = parser.parse_args()
try:
    import pymysql
except ImportError:
    sys.exit('Install PyMySQL in a local virtual environment first: python -m pip install pymysql')

host = os.environ.get('CLOUD_DB_HOST') or input('Cloud DB host: ').strip()
port = int(os.environ.get('CLOUD_DB_PORT') or input('Cloud DB port: ').strip())
database = os.environ.get('CLOUD_DB_NAME') or input('EMPTY cloud database name: ').strip()
user = os.environ.get('CLOUD_DB_USER') or input('Cloud DB user: ').strip()
password = os.environ.get('CLOUD_DB_PASSWORD') or getpass.getpass('Cloud DB password (hidden): ')
if database.lower() in {'mysql', 'sys', 'information_schema', 'performance_schema'}:
    sys.exit('Refusing a system database.')
try:
    addresses = {ipaddress.ip_address(r[4][0]) for r in socket.getaddrinfo(host, port, type=socket.SOCK_STREAM)}
    if not addresses or any(not address.is_global for address in addresses):
        sys.exit('Refusing a local, private, reserved, or loopback database address.')
    context = ssl.create_default_context(cafile=args.ca)
    connection = pymysql.connect(host=host, port=port, user=user, password=password,
                                 database=database, ssl=context, charset='utf8mb4',
                                 connect_timeout=10, read_timeout=30, write_timeout=30)
    with connection.cursor() as cursor:
        cursor.execute('SHOW FULL TABLES')
        if cursor.fetchall():
            sys.exit('Refusing to initialize: the selected cloud database already has tables or views.')
        sql = Path(__file__).with_name('schema.sql').read_text(encoding='utf-8')
        sql = re.sub(r'--[^\n]*', '', sql)
        statements = [s.strip() for s in sql.split(';') if s.strip()]
        if len(statements) != 7 or any(not s.upper().startswith('CREATE TABLE ') for s in statements):
            sys.exit('Unexpected initialization script; refusing to execute.')
        for statement in statements:
            cursor.execute(statement)
        connection.commit()
        cursor.execute('SHOW TABLES')
        print('Created cloud tables:', ', '.join(r[0] for r in cursor.fetchall()))
    connection.close()
except Exception as exc:
    # Do not print driver errors that might include sensitive connection information.
    print('Initialization failed:', type(exc).__name__, file=sys.stderr)
    print('DDL may have partially completed. Inspect the target; do not drop or overwrite existing tables.', file=sys.stderr)
    sys.exit(1)
