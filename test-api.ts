import axios from 'axios';

async function test() {
  try {
    const res = await axios.post('http://localhost:3000/api/auth/login', {
      email: 'admin@acme.com',
      password: 'admin123'
    });
    console.log('Login successful:', res.data.user.email);
    
    const token = res.data.accessToken;
    const authConfig = { headers: { Authorization: `Bearer ${token}` } };
    
    const [overview, telemetry, alerts, depts, keys, users] = await Promise.all([
      axios.get('http://localhost:3000/api/analytics/overview', authConfig),
      axios.get('http://localhost:3000/api/telemetry', authConfig),
      axios.get('http://localhost:3000/api/alerts', authConfig),
      axios.get('http://localhost:3000/api/departments', authConfig),
      axios.get('http://localhost:3000/api/api-keys', authConfig),
      axios.get('http://localhost:3000/api/users', authConfig)
    ]);
    
    console.log('Overview:', overview.data);
    console.log('Telemetry count:', telemetry.data.length);
    console.log('Depts count:', depts.data.length);
    console.log('Keys count:', keys.data.length);
    console.log('Users count:', users.data.length);
    
    console.log('All endpoints successful!');
  } catch (err: any) {
    console.error('Test failed:', err.response?.data || err.message);
  }
}

test();
