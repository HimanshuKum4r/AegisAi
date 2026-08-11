import axios from 'axios';

async function testGateway() {
  try {
    const loginRes = await axios.post('http://localhost:3000/api/auth/login', {
      email: 'admin@acme.com',
      password: 'admin123'
    });
    const token = loginRes.data.accessToken;
    const authConfig = { headers: { Authorization: `Bearer ${token}` } };
    
    const deptsRes = await axios.get('http://localhost:3000/api/departments', authConfig);
    const departmentId = deptsRes.data[0].id;
    
    console.log('Testing gateway with dept:', departmentId);
    
    const chatRes = await axios.post('http://localhost:3000/api/gateway/chat', {
      provider: 'openai',
      model: 'gpt-4o-mini',
      prompt: 'Hello world',
      departmentId: departmentId
    }, authConfig);
    
    console.log('Gateway response:', chatRes.data);
  } catch (err: any) {
    console.error('Gateway test failed:', err.response?.data || err.message);
  }
}

testGateway();
