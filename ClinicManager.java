public class ClinicManager {
    public static final String MIN_ID = "";
    public static final String MAX_ID = "\uFFFF\uFFFF\uFFFF\uFFFF";

    // deterministic PRNG for treap priorities (no imports)
    private static int RNG = 0x9E3779B9;
    private static int rand() {
        int x = RNG;
        x ^= (x << 13);
        x ^= (x >>> 17);
        x ^= (x << 5);
        RNG = x;
        return x & 0x7fffffff;
    }

    private final DoctorTreap doctors = new DoctorTreap();
    private final PatientTreap patients = new PatientTreap();
    private final LoadTreap loads = new LoadTreap();

    public ClinicManager() {
        // O(1)
    }

    public void doctorEnter(String doctorId) {
        validateId(doctorId);
        if (doctors.find(doctorId) != null) throw new IllegalArgumentException();

        Doctor d = new Doctor(doctorId);
        doctors.insert(doctorId, d);
        loads.add(0, +1);
    }

    public void doctorLeave(String doctorId) {
        validateId(doctorId);
        Doctor d = doctors.find(doctorId);
        if (d == null) throw new IllegalArgumentException();
        if (d.load != 0) throw new IllegalArgumentException();

        doctors.erase(doctorId);
        loads.add(0, -1);
    }

    public void patientEnter(String doctorId, String patientId) {
        validateId(doctorId);
        validateId(patientId);

        Doctor d = doctors.find(doctorId);
        if (d == null) throw new IllegalArgumentException();
        if (patients.find(patientId) != null) throw new IllegalArgumentException();

        PatientNode node = new PatientNode(patientId);
        d.enqueue(node);

        Patient p = new Patient(patientId, d, node);
        patients.insert(patientId, p);

        updateDoctorLoad(d, d.load + 1);
    }

    public String nextPatientLeave(String doctorId) {
        validateId(doctorId);
        Doctor d = doctors.find(doctorId);
        if (d == null) throw new IllegalArgumentException();
        if (d.load == 0) throw new IllegalArgumentException();

        PatientNode node = d.dequeue();
        patients.erase(node.patientId);

        updateDoctorLoad(d, d.load - 1);
        return node.patientId;
    }

    public void patientLeaveEarly(String patientId) {
        validateId(patientId);
        Patient p = patients.find(patientId);
        if (p == null) throw new IllegalArgumentException();

        Doctor d = p.doctor;
        d.detach(p.node);

        patients.erase(patientId);

        updateDoctorLoad(d, d.load - 1);
    }

    public int numPatients(String doctorId) {
        validateId(doctorId);
        Doctor d = doctors.find(doctorId);
        if (d == null) throw new IllegalArgumentException();
        return d.load;
    }

    public String nextPatient(String doctorId) {
        validateId(doctorId);
        Doctor d = doctors.find(doctorId);
        if (d == null) throw new IllegalArgumentException();
        if (d.load == 0) throw new IllegalArgumentException();
        return d.head.patientId;
    }

    public String waitingForDoctor(String patientId) {
        validateId(patientId);
        Patient p = patients.find(patientId);
        if (p == null) throw new IllegalArgumentException();
        return p.doctor.id;
    }

    public int numDoctorsWithLoadInRange(int low, int high) {
        if (low > high) return 0;
        return (int) loads.countInRange(low, high);
    }

    public int averageLoadWithinRange(int low, int high) {
        if (low > high) return 0;
        LoadTreap.Pair p = loads.sumAndCountInRange(low, high);
        if (p.count == 0) return 0;
        return (int) (p.sum / p.count); // floor
    }

    // ---------- helpers ----------

    private static void validateId(String id) {
        if (id == null) throw new IllegalArgumentException();
        // Use MIN_ID/MAX_ID as sentinels (also satisfies the "use these fields" requirement)
        if (id.compareTo(MIN_ID) <= 0) throw new IllegalArgumentException();
        if (id.compareTo(MAX_ID) >= 0) throw new IllegalArgumentException();
    }

    private void updateDoctorLoad(Doctor d, int newLoad) {
        int old = d.load;
        if (old == newLoad) return;
        loads.add(old, -1);
        loads.add(newLoad, +1);
        d.load = newLoad;
    }

    // ---------- models ----------

    private static final class Doctor {
        final String id;
        PatientNode head;
        PatientNode tail;
        int load;

        Doctor(String id) {
            this.id = id;
            this.head = null;
            this.tail = null;
            this.load = 0;
        }

        void enqueue(PatientNode n) {
            n.prev = tail;
            n.next = null;
            if (tail != null) tail.next = n;
            else head = n;
            tail = n;
        }

        PatientNode dequeue() {
            PatientNode n = head; // precondition: load>0 => head!=null
            detach(n);
            return n;
        }

        void detach(PatientNode n) {
            PatientNode p = n.prev;
            PatientNode q = n.next;

            if (p != null) p.next = q;
            else head = q;

            if (q != null) q.prev = p;
            else tail = p;

            n.prev = null;
            n.next = null;
        }
    }

    private static final class PatientNode {
        final String patientId;
        PatientNode prev;
        PatientNode next;

        PatientNode(String patientId) {
            this.patientId = patientId;
        }
    }

    private static final class Patient {
        final String id;
        final Doctor doctor;
        final PatientNode node;

        Patient(String id, Doctor doctor, PatientNode node) {
            this.id = id;
            this.doctor = doctor;
            this.node = node;
        }
    }

    // ---------- Treap: doctors (key=String) ----------

    private static final class DoctorTreap {
        private static final class Node {
            String key;
            Doctor val;
            int pri;
            Node left, right;

            Node(String key, Doctor val) {
                this.key = key;
                this.val = val;
                this.pri = rand();
            }
        }

        private Node root;

        Doctor find(String key) {
            Node cur = root;
            while (cur != null) {
                int c = key.compareTo(cur.key);
                if (c == 0) return cur.val;
                cur = (c < 0) ? cur.left : cur.right;
            }
            return null;
        }

        void insert(String key, Doctor val) {
            root = insert(root, key, val);
        }

        void erase(String key) {
            root = erase(root, key);
        }

        private static Node merge(Node a, Node b) {
            if (a == null) return b;
            if (b == null) return a;
            if (a.pri < b.pri) {
                a.right = merge(a.right, b);
                return a;
            } else {
                b.left = merge(a, b.left);
                return b;
            }
        }

        private static Node rotateRight(Node y) {
            Node x = y.left;
            y.left = x.right;
            x.right = y;
            return x;
        }

        private static Node rotateLeft(Node x) {
            Node y = x.right;
            x.right = y.left;
            y.left = x;
            return y;
        }

        private static Node insert(Node n, String key, Doctor val) {
            if (n == null) return new Node(key, val);
            int c = key.compareTo(n.key);
            if (c < 0) {
                n.left = insert(n.left, key, val);
                if (n.left != null && n.left.pri < n.pri) n = rotateRight(n);
            } else if (c > 0) {
                n.right = insert(n.right, key, val);
                if (n.right != null && n.right.pri < n.pri) n = rotateLeft(n);
            } else {
                n.val = val;
            }
            return n;
        }

        private static Node erase(Node n, String key) {
            if (n == null) return null;
            int c = key.compareTo(n.key);
            if (c == 0) return merge(n.left, n.right);
            if (c < 0) n.left = erase(n.left, key);
            else n.right = erase(n.right, key);
            return n;
        }
    }

    // ---------- Treap: patients (key=String) ----------

    private static final class PatientTreap {
        private static final class Node {
            String key;
            Patient val;
            int pri;
            Node left, right;

            Node(String key, Patient val) {
                this.key = key;
                this.val = val;
                this.pri = rand();
            }
        }

        private Node root;

        Patient find(String key) {
            Node cur = root;
            while (cur != null) {
                int c = key.compareTo(cur.key);
                if (c == 0) return cur.val;
                cur = (c < 0) ? cur.left : cur.right;
            }
            return null;
        }

        void insert(String key, Patient val) {
            root = insert(root, key, val);
        }

        void erase(String key) {
            root = erase(root, key);
        }

        private static Node merge(Node a, Node b) {
            if (a == null) return b;
            if (b == null) return a;
            if (a.pri < b.pri) {
                a.right = merge(a.right, b);
                return a;
            } else {
                b.left = merge(a, b.left);
                return b;
            }
        }

        private static Node rotateRight(Node y) {
            Node x = y.left;
            y.left = x.right;
            x.right = y;
            return x;
        }

        private static Node rotateLeft(Node x) {
            Node y = x.right;
            x.right = y.left;
            y.left = x;
            return y;
        }

        private static Node insert(Node n, String key, Patient val) {
            if (n == null) return new Node(key, val);
            int c = key.compareTo(n.key);
            if (c < 0) {
                n.left = insert(n.left, key, val);
                if (n.left != null && n.left.pri < n.pri) n = rotateRight(n);
            } else if (c > 0) {
                n.right = insert(n.right, key, val);
                if (n.right != null && n.right.pri < n.pri) n = rotateLeft(n);
            } else {
                n.val = val;
            }
            return n;
        }

        private static Node erase(Node n, String key) {
            if (n == null) return null;
            int c = key.compareTo(n.key);
            if (c == 0) return merge(n.left, n.right);
            if (c < 0) n.left = erase(n.left, key);
            else n.right = erase(n.right, key);
            return n;
        }
    }

    // ---------- Treap: loads (key=int, stores count of doctors at each load) ----------

    private static final class LoadTreap {
        static final class Pair {
            long sum;
            long count;
            Pair(long s, long c) { sum = s; count = c; }
        }

        private static final class Node {
            int key;      // load value
            long count;   // number of doctors with this load
            long subSum;  // sum of key*count in subtree
            long subCnt;  // total count in subtree
            int pri;
            Node left, right;

            Node(int key, long count) {
                this.key = key;
                this.count = count;
                this.pri = rand();
                update(this);
            }
        }

        private Node root;

        private static void update(Node n) {
            if (n == null) return;
            n.subSum = (long)n.key * n.count;
            n.subCnt = n.count;
            if (n.left != null) {
                n.subSum += n.left.subSum;
                n.subCnt += n.left.subCnt;
            }
            if (n.right != null) {
                n.subSum += n.right.subSum;
                n.subCnt += n.right.subCnt;
            }
        }

        void add(int key, long delta) {
            root = add(root, key, delta);
        }

        private static Node add(Node n, int key, long delta) {
            if (n == null) {
                return delta != 0 ? new Node(key, delta) : null;
            }
            if (key == n.key) {
                n.count += delta;
                if (n.count == 0) {
                    return merge(n.left, n.right);
                }
                update(n);
                return n;
            }
            if (key < n.key) {
                n.left = add(n.left, key, delta);
                if (n.left != null && n.left.pri < n.pri) n = rotateRight(n);
            } else {
                n.right = add(n.right, key, delta);
                if (n.right != null && n.right.pri < n.pri) n = rotateLeft(n);
            }
            update(n);
            return n;
        }

        long countInRange(int low, int high) {
            return sumAndCountInRange(low, high).count;
        }

        Pair sumAndCountInRange(int low, int high) {
            return query(root, low, high);
        }

        private static Pair query(Node n, int low, int high) {
            if (n == null) return new Pair(0, 0);

            if (n.key < low) {
                // Node is below range, go right
                return query(n.right, low, high);
            }
            if (n.key > high) {
                // Node is above range, go left
                return query(n.left, low, high);
            }

            // n.key is in [low, high]
            long sum = (long)n.key * n.count;
            long cnt = n.count;

            // Add everything from left subtree that's >= low
            Pair leftP = query(n.left, low, high);
            sum += leftP.sum;
            cnt += leftP.count;

            // Add everything from right subtree that's <= high
            Pair rightP = query(n.right, low, high);
            sum += rightP.sum;
            cnt += rightP.count;

            return new Pair(sum, cnt);
        }

        private static Node merge(Node a, Node b) {
            if (a == null) return b;
            if (b == null) return a;
            if (a.pri < b.pri) {
                a.right = merge(a.right, b);
                update(a);
                return a;
            } else {
                b.left = merge(a, b.left);
                update(b);
                return b;
            }
        }

        private static Node rotateRight(Node y) {
            Node x = y.left;
            y.left = x.right;
            x.right = y;
            update(y);
            update(x);
            return x;
        }

        private static Node rotateLeft(Node x) {
            Node y = x.right;
            x.right = y.left;
            y.left = x;
            update(x);
            update(y);
            return y;
        }
    }
}